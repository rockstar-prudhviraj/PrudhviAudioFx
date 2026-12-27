@file:Suppress("DEPRECATION")

package com.prudhviaudiofx.app.dsp

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import com.prudhviaudiofx.app.ai.LiveAiSeparator
import com.prudhviaudiofx.app.model.AudioFocus
import com.prudhviaudiofx.app.model.ConnectedSession
import com.prudhviaudiofx.app.model.FxRoutingMode
import com.prudhviaudiofx.app.model.OmniFxState
import com.prudhviaudiofx.app.model.ReverbMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class UniversalDspManager(
    private val scope: CoroutineScope,
    private val onSleepFinished: () -> Unit,
    private val onSessionsChanged: (
        attachedIds: List<Int>,
        knownApps: List<ConnectedSession>,
        globalMixFailed: Boolean,
    ) -> Unit,
    private val onCaptureStatusChanged: (
        active: Boolean,
        blocked: Boolean,
        error: String?,
    ) -> Unit = { _, _, _ -> },
    private val onSleepRemainingChanged: (Int) -> Unit = {},
    private val liveAiSeparator: LiveAiSeparator? = null,
) {
    private data class SessionEffects(
        val equalizer: Equalizer?,
        val bassBoost: BassBoost?,
        val virtualizer: Virtualizer?,
        val loudness: LoudnessEnhancer?,
        val reverb: PresetReverb?,
    )

    private val dspLock = Any()
    private val captureLock = Any()

    // Guarded by dspLock
    private val effectsMap = LinkedHashMap<Int, SessionEffects>()
    private val knownAppSessions = LinkedHashMap<Int, String>()

    @Volatile
    private var currentState: OmniFxState = OmniFxState()

    @Volatile
    private var globalMixFailed: Boolean = false

    @Volatile
    private var captureActive: Boolean = false

    @Volatile
    private var lastRecoveryAttemptMs: Long = 0L

    // Guarded by captureLock
    private var mediaProjection: MediaProjection? = null
    private var captureJob: Job? = null

    private val sleepLock = Any()
    private var sleepJob: Job? = null

    fun applyState(newState: OmniFxState) {
        val safe = newState.sanitized()
        val needsRecovery: Boolean
        val routingChanged: Boolean
        val isEmpty: Boolean
        synchronized(dspLock) {
            routingChanged = currentState.routingMode != safe.routingMode
            currentState = safe
            isEmpty = effectsMap.isEmpty()
            needsRecovery = if (!routingChanged && !isEmpty) {
                var deadFound = false
                effectsMap.values.forEach { holder ->
                    if (!applyEffectsToHolderLocked(holder, safe)) {
                        deadFound = true
                    }
                }
                deadFound
            } else {
                false
            }
        }

        if (routingChanged || isEmpty) {
            reconcileAttachments()
        } else if (needsRecovery) {
            maybeRecoverDeadEffects()
        }
    }

    fun registerAppSession(sessionId: Int, packageName: String) {
        if (sessionId <= 0) return
        val cleanPkg = packageName.ifBlank { "unknown" }
        synchronized(dspLock) {
            // Keep bounded to prevent unbounded growth from misbehaving external apps.
            if (!knownAppSessions.containsKey(sessionId) && (knownAppSessions.size >= MAX_KNOWN_APP_SESSIONS)) {
                val oldestKey = knownAppSessions.entries.firstOrNull()?.key
                if (oldestKey != null) {
                    knownAppSessions.remove(oldestKey)
                    detachSessionLocked(oldestKey)
                }
            }
            knownAppSessions[sessionId] = cleanPkg
        }
        reconcileAttachments()
    }

    fun unregisterAppSession(sessionId: Int) {
        if (sessionId <= 0) return
        synchronized(dspLock) {
            knownAppSessions.remove(sessionId)
            detachSessionLocked(sessionId)
        }
        reconcileAttachments()
    }

    fun reconcileAttachments() {
        val snapshotIds: List<Int>
        val snapshotKnown: List<ConnectedSession>
        val snapshotFailed: Boolean

        synchronized(dspLock) {
            val mode = currentState.routingMode
            val appSessionIds = knownAppSessions.keys.sorted()

            when (mode) {
                FxRoutingMode.GLOBAL_MIX -> {
                    val globalAttached = attachSessionLocked(GLOBAL_SESSION_ID)
                    globalMixFailed = !globalAttached
                    if (globalAttached) {
                        effectsMap.keys.asSequence()
                            .filter { it > 0 }
                            .toList()
                            .forEach { detachSessionLocked(it) }
                    } else {
                        appSessionIds.forEach { attachSessionLocked(it) }
                        effectsMap.keys.asSequence()
                            .filter { (it > 0) && !knownAppSessions.containsKey(it) }
                            .toList()
                            .forEach { detachSessionLocked(it) }
                    }
                }

                FxRoutingMode.AUTO_PER_APP -> {
                    if (appSessionIds.isNotEmpty()) {
                        var anyAppAttached = false
                        appSessionIds.forEach { id ->
                            if (attachSessionLocked(id)) {
                                anyAppAttached = true
                            }
                        }
                        effectsMap.keys.asSequence()
                            .filter { (it > 0) && !knownAppSessions.containsKey(it) }
                            .toList()
                            .forEach { detachSessionLocked(it) }

                        globalMixFailed = if (anyAppAttached) {
                            detachSessionLocked(GLOBAL_SESSION_ID)
                            false
                        } else {
                            !attachSessionLocked(GLOBAL_SESSION_ID)
                        }
                    } else {
                        globalMixFailed = !attachSessionLocked(GLOBAL_SESSION_ID)
                    }
                }

                FxRoutingMode.DUAL -> {
                    globalMixFailed = !attachSessionLocked(GLOBAL_SESSION_ID)
                    appSessionIds.forEach { attachSessionLocked(it) }
                    effectsMap.keys.asSequence()
                        .filter { (it > 0) && !knownAppSessions.containsKey(it) }
                        .toList()
                        .forEach { detachSessionLocked(it) }
                }
            }

            effectsMap.values.forEach { holder ->
                applyEffectsToHolderLocked(holder, currentState)
            }

            snapshotIds = effectsMap.keys.sorted()
            snapshotKnown = knownAppSessions.entries
                .map { (id, pkg) -> ConnectedSession(sessionId = id, packageName = pkg) }
                .sortedBy { it.sessionId }
            snapshotFailed = globalMixFailed
        }

        // Notify listeners outside dspLock to eliminate deadlock risk.
        onSessionsChanged(snapshotIds, snapshotKnown, snapshotFailed)
    }

    private fun maybeRecoverDeadEffects() {
        val now = SystemClock.elapsedRealtime()
        if ((now - lastRecoveryAttemptMs) < RECOVERY_COOLDOWN_MS) return
        lastRecoveryAttemptMs = now
        Log.w(TAG, "Detected stale/dead AudioEffect; releasing and re-attaching DSP sessions")
        synchronized(dspLock) {
            effectsMap.keys.toList().forEach { detachSessionLocked(it) }
        }
        reconcileAttachments()
    }

    private fun attachSessionLocked(sessionId: Int): Boolean {
        if (sessionId < 0) return false
        if (effectsMap.containsKey(sessionId)) return true

        val eq = runCatching { Equalizer(EFFECT_PRIORITY, sessionId) }
            .onFailure { Log.w(TAG, "Equalizer attach failed for session=$sessionId: ${it.message}") }
            .getOrNull()
        val bass = runCatching { BassBoost(EFFECT_PRIORITY, sessionId) }
            .onFailure { Log.w(TAG, "BassBoost attach failed for session=$sessionId: ${it.message}") }
            .getOrNull()
        val virtualizer = runCatching { Virtualizer(EFFECT_PRIORITY, sessionId) }
            .onFailure { Log.w(TAG, "Virtualizer attach failed for session=$sessionId: ${it.message}") }
            .getOrNull()
        val loudness = runCatching { LoudnessEnhancer(sessionId) }
            .onFailure { Log.w(TAG, "LoudnessEnhancer attach failed for session=$sessionId: ${it.message}") }
            .getOrNull()
        val reverb = runCatching { PresetReverb(EFFECT_PRIORITY, sessionId) }
            .onFailure { Log.w(TAG, "PresetReverb attach failed for session=$sessionId: ${it.message}") }
            .getOrNull()

        return if ((eq != null) || (bass != null) || (virtualizer != null) || (loudness != null) || (reverb != null)) {
            val holder = SessionEffects(eq, bass, virtualizer, loudness, reverb)
            effectsMap[sessionId] = holder
            applyEffectsToHolderLocked(holder, currentState)
            Log.d(
                TAG,
                "Attached DSP to session=$sessionId (eq=${eq != null}, bass=${bass != null}, " +
                    "virt=${virtualizer != null}, loud=${loudness != null}, rev=${reverb != null})",
            )
            true
        } else {
            Log.w(TAG, "All effects failed to attach for session=$sessionId")
            false
        }
    }

    private fun detachSessionLocked(sessionId: Int) {
        effectsMap.remove(sessionId)?.let { (eq, bass, virtualizer, loudness, reverb) ->
            runCatching { eq?.release() }
            runCatching { bass?.release() }
            runCatching { virtualizer?.release() }
            runCatching { loudness?.release() }
            runCatching { reverb?.release() }
            Log.d(TAG, "Detached DSP from session=$sessionId")
        }
    }

    /**
     * Returns `false` if any attached native effect threw an unexpected error
     * (for example, DEAD_OBJECT after an audioserver restart or device handoff).
     */
    private fun applyEffectsToHolderLocked(holder: SessionEffects, state: OmniFxState): Boolean {
        val active = state.enabled
        var allHealthy = true

        holder.equalizer?.let { eq ->
            runCatching {
                eq.enabled = active
                val bands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                if ((bands > 0) && (range != null) && (range.size >= 2)) {
                    val minLevel = minOf(range[0].toInt(), range[1].toInt())
                    val maxLevel = maxOf(range[0].toInt(), range[1].toInt())

                    for (i in 0 until bands) {
                        val centerFreqHz = runCatching { eq.getCenterFreq(i.toShort()) / 1000f }
                            .getOrDefault(-1f)
                        val db = computeBandGainDb(
                            bandIndex = i,
                            bandCount = bands,
                            centerFreqHz = centerFreqHz,
                            state = state,
                        )
                        val targetMb = (db * 100f).toInt().coerceIn(minLevel, maxLevel).toShort()
                        eq.setBandLevel(i.toShort(), targetMb)
                    }
                }
            }.onFailure {
                allHealthy = false
                Log.w(TAG, "Equalizer update failed: ${it.message}")
            }
        }

        holder.bassBoost?.let { bass ->
            runCatching {
                val strength = ((state.bassDb.coerceAtLeast(0f) / 15f) * 1000f)
                    .toInt()
                    .coerceIn(0, 1000)
                    .toShort()
                bass.enabled = active && (strength > 0)
                if (bass.strengthSupported) {
                    bass.setStrength(strength)
                }
            }.onFailure {
                allHealthy = false
                Log.w(TAG, "BassBoost update failed: ${it.message}")
            }
        }

        holder.virtualizer?.let { virt ->
            runCatching {
                val strength = state.surround3d.coerceIn(0, 1000).toShort()
                virt.enabled = active && !captureActive && (strength > 0)
                if (virt.strengthSupported) {
                    virt.setStrength(strength)
                }
            }.onFailure {
                allHealthy = false
                Log.w(TAG, "Virtualizer update failed: ${it.message}")
            }
        }

        holder.loudness?.let { loudness ->
            runCatching {
                val gainMb = state.loudnessBoostMb.coerceIn(0, 1500)
                loudness.setTargetGain(gainMb)
                loudness.enabled = active && (gainMb > 0)
            }.onFailure {
                allHealthy = false
                Log.w(TAG, "LoudnessEnhancer update failed: ${it.message}")
            }
        }

        holder.reverb?.let { rev ->
            runCatching {
                val preset = toNativeReverbPreset(state.reverbMode)
                val enableNative = active && !captureActive &&
                    (state.reverbMode != ReverbMode.OFF) && (state.reverbAmount > 0.01f)
                rev.preset = preset
                rev.enabled = enableNative
            }.onFailure {
                // Some OEMs don't support PresetReverb on Session 0; do not force retry loop.
                Log.w(TAG, "PresetReverb update failed: ${it.message}")
            }
        }

        return allHealthy
    }

    private fun reapplyAllEffectsSafe() {
        val stateSnapshot: OmniFxState
        synchronized(dspLock) {
            stateSnapshot = currentState
            effectsMap.values.forEach { applyEffectsToHolderLocked(it, stateSnapshot) }
        }
    }

    private fun toNativeReverbPreset(mode: ReverbMode): Short = when (mode) {
        ReverbMode.OFF -> PresetReverb.PRESET_NONE
        ReverbMode.SMALL_ROOM -> PresetReverb.PRESET_SMALLROOM
        ReverbMode.MEDIUM_HALL -> PresetReverb.PRESET_MEDIUMHALL
        ReverbMode.LARGE_HALL -> PresetReverb.PRESET_LARGEHALL
        ReverbMode.PLATE -> PresetReverb.PRESET_PLATE
    }

    fun startSystemCapture(projection: MediaProjection): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            runCatching { projection.stop() }
            onCaptureStatusChanged(
                false,
                false,
                "System Capture (Slowed/Pitch/8D) requires Android 10 (API 29) or higher.",
            )
            return false
        }
        return startSystemCaptureApi29(projection)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun startSystemCaptureApi29(projection: MediaProjection): Boolean {
        stopSystemCapture()

        synchronized(captureLock) {
            mediaProjection = projection
            captureActive = true
        }

        val callbackRegistered = runCatching {
            projection.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        val isCurrent = synchronized(captureLock) { mediaProjection === projection }
                        if (isCurrent) {
                            stopSystemCapture()
                        }
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        }.onFailure { error ->
            Log.e(TAG, "MediaProjection.registerCallback failed", error)
        }.isSuccess

        if (!callbackRegistered) {
            stopSystemCapture()
            onCaptureStatusChanged(false, false, "Screen capture session expired. Please try again.")
            return false
        }

        onCaptureStatusChanged(true, false, null)
        reapplyAllEffectsSafe()

        val job = scope.launch(Dispatchers.IO) {
            val sampleRate = 44100
            val channelConfigIn = AudioFormat.CHANNEL_IN_STEREO
            val channelConfigOut = AudioFormat.CHANNEL_OUT_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT

            val recordMinBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfigIn, encoding)
            val trackMinBuf = AudioTrack.getMinBufferSize(sampleRate, channelConfigOut, encoding)
            val bufferBytes = maxOf(recordMinBuf, trackMinBuf, 4096) * 2

            var record: AudioRecord? = null
            var track: AudioTrack? = null
            var reportedError: String? = null

            try {
                record = runCatching {
                    createPlaybackCaptureRecord(
                        projection = projection,
                        sampleRate = sampleRate,
                        channelConfigIn = channelConfigIn,
                        encoding = encoding,
                        bufferSizeBytes = bufferBytes,
                    )
                }.getOrElse { error ->
                    Log.e(TAG, "AudioRecord creation failed", error)
                    reportedError = "Audio capture permission required or unsupported on this device."
                    null
                }

                if (record == null) return@launch

                track = runCatching {
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build(),
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(encoding)
                                .setSampleRate(sampleRate)
                                .setChannelMask(channelConfigOut)
                                .build(),
                        )
                        .setBufferSizeInBytes(bufferBytes)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                }.getOrElse { error ->
                    Log.e(TAG, "AudioTrack creation failed", error)
                    reportedError = "Unable to open audio output stream: ${error.message}"
                    null
                }

                if (track == null) return@launch

                if ((record.state != AudioRecord.STATE_INITIALIZED) ||
                    (track.state != AudioTrack.STATE_INITIALIZED)
                ) {
                    reportedError = "Audio capture stream failed to initialize on this device."
                    return@launch
                }

                record.startRecording()
                track.play()

                val shortBuf = ShortArray((bufferBytes / 4).coerceAtLeast(1024))
                val processor = CaptureFxProcessor(sampleRate)
                var phase = 0.0
                var silentBuffers = 0
                var reportedBlocked = false

                while (isActive && (record.recordingState == AudioRecord.RECORDSTATE_RECORDING)) {
                    val read = record.read(shortBuf, 0, shortBuf.size)
                    if (read < 0) {
                        Log.w(TAG, "AudioRecord.read returned error=$read; stopping capture")
                        reportedError = "Capture stopped by system (code $read)."
                        break
                    }
                    if (read == 0) {
                        // Prevent busy-waiting CPU spike when HAL temporarily yields 0 frames.
                        delay(10.milliseconds)
                        continue
                    }
                    if (read > 1) {
                        val evenRead = read and 1.inv()
                        var hasSignal = false
                        for (idx in 0 until evenRead step 16) {
                            if (abs(shortBuf[idx].toInt()) > 2) {
                                hasSignal = true
                                break
                            }
                        }

                        if (!hasSignal) {
                            silentBuffers++
                            // Flush stale Live AI buffers after 2.0s of silence (no ghost playback on pause/track change)
                            val chunkSec = (evenRead / 2).toDouble() / sampleRate.toDouble()
                            liveAiSeparator?.onInputSilence(chunkSec)
                            if ((silentBuffers > 60) && !reportedBlocked) {
                                reportedBlocked = true
                                onCaptureStatusChanged(true, true, null)
                            }
                            continue
                        } else {
                            silentBuffers = 0
                            if (reportedBlocked) {
                                reportedBlocked = false
                                onCaptureStatusChanged(true, false, null)
                            }
                        }

                        val snapshot = currentState
                        val aiHandled = if (snapshot.enabled && snapshot.liveAiEnabled &&
                            snapshot.focusMode != AudioFocus.FULL && liveAiSeparator != null
                        ) {
                            liveAiSeparator.processInterleavedShortsInPlace(
                                samples = shortBuf,
                                length = evenRead,
                                sampleRate = sampleRate,
                                focusMode = snapshot.focusMode,
                            )
                        } else {
                            false
                        }
                        processor.processInPlace(
                            samples = shortBuf,
                            length = evenRead,
                            state = snapshot,
                            applyFocusStft = !aiHandled,
                        )
                        phase = applySpatialMathInPlace(
                            samples = shortBuf,
                            length = evenRead,
                            sampleRate = sampleRate,
                            phase = phase,
                            state = snapshot,
                        )
                        val written = track.write(shortBuf, 0, evenRead)
                        if (written < 0) {
                            Log.w(TAG, "AudioTrack.write returned error=$written; stopping capture")
                            reportedError = "Audio output interrupted (code $written)."
                            break
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "System capture loop failed safely", t)
                reportedError = "Capture stopped: ${t.message ?: "unexpected audio error"}"
            } finally {
                runCatching { record?.stop() }
                runCatching { record?.release() }
                runCatching { track?.stop() }
                runCatching { track?.release() }
                liveAiSeparator?.reset(deactivate = true)

                val shouldReset = synchronized(captureLock) {
                    if (mediaProjection === projection) {
                        mediaProjection = null
                        captureJob = null
                        captureActive = false
                        true
                    } else {
                        false
                    }
                }

                if (shouldReset) {
                    runCatching { projection.stop() }
                    reapplyAllEffectsSafe()
                    onCaptureStatusChanged(false, false, reportedError)
                }
            }
        }

        synchronized(captureLock) {
            if (mediaProjection === projection) {
                captureJob = job
            } else {
                job.cancel()
            }
        }
        return true
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun createPlaybackCaptureRecord(
        projection: MediaProjection,
        sampleRate: Int,
        channelConfigIn: Int,
        encoding: Int,
        bufferSizeBytes: Int,
    ): AudioRecord {
        val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .excludeUid(Process.myUid())
            .build()

        return AudioRecord.Builder()
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(encoding)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelConfigIn)
                    .build(),
            )
            .setBufferSizeInBytes(bufferSizeBytes)
            .setAudioPlaybackCaptureConfig(captureConfig)
            .build()
    }

    fun stopSystemCapture() {
        val jobToCancel: Job?
        val projectionToStop: MediaProjection?
        val wasActive: Boolean

        synchronized(captureLock) {
            jobToCancel = captureJob
            captureJob = null
            projectionToStop = mediaProjection
            mediaProjection = null
            wasActive = captureActive
            captureActive = false
        }

        jobToCancel?.cancel()
        if (projectionToStop != null) {
            runCatching { projectionToStop.stop() }
        }
        if (wasActive) {
            reapplyAllEffectsSafe()
        }
        onCaptureStatusChanged(false, false, null)
    }

    fun startSleepTimer(minutes: Int) {
        val safeMinutes = minutes.coerceIn(0, MAX_SLEEP_MINUTES)
        val newJob: Job?
        synchronized(sleepLock) {
            sleepJob?.cancel()
            sleepJob = null
            if (safeMinutes <= 0) {
                newJob = null
            } else {
                var remainingSeconds = safeMinutes * 60
                onSleepRemainingChanged(remainingSeconds)
                newJob = scope.launch {
                    while ((remainingSeconds > 0) && isActive) {
                        delay(1.seconds)
                        remainingSeconds--
                        onSleepRemainingChanged(remainingSeconds)
                    }
                    if (isActive) {
                        stopSystemCapture()
                        onSleepFinished()
                    }
                }
                sleepJob = newJob
            }
        }
        if (newJob == null) {
            onSleepRemainingChanged(0)
        }
    }

    fun activeSessionIds(): List<Int> = synchronized(dspLock) {
        effectsMap.keys.sorted()
    }

    fun knownSessions(): List<ConnectedSession> = synchronized(dspLock) {
        knownAppSessions.entries
            .map { (id, pkg) -> ConnectedSession(sessionId = id, packageName = pkg) }
            .sortedBy { it.sessionId }
    }

    fun isGlobalMixFailed(): Boolean = globalMixFailed

    fun releaseAll() {
        synchronized(sleepLock) {
            sleepJob?.cancel()
            sleepJob = null
        }
        onSleepRemainingChanged(0)
        stopSystemCapture()

        val emptyIds: List<Int>
        val emptyKnown: List<ConnectedSession>
        val failed: Boolean
        synchronized(dspLock) {
            effectsMap.keys.toList().forEach { detachSessionLocked(it) }
            knownAppSessions.clear()
            emptyIds = emptyList()
            emptyKnown = emptyList()
            failed = globalMixFailed
        }
        onSessionsChanged(emptyIds, emptyKnown, failed)
    }

    /**
     * Stateful real-time capture DSP processor combining:
     * 1) Hann-windowed dual-tap pitch/speed shifter (for Slowed + Reverb & Nightcore)
     * 2) 4-comb damped stereo reverb (for warm lush Hall / Cathedral / Plate / Room wash)
     */
    class CaptureFxProcessor(sampleRate: Int = 44100) {
        private val safeSampleRate = sampleRate.coerceIn(8000, 192000)
        private val srScale = safeSampleRate / 44100f
        private val focusStft = AudioFocusStft(safeSampleRate)

        // Pitch-shifter ring buffer (power of 2 for fast masking)
        private val grainSize = 4096
        private val grainMask = grainSize - 1
        private val pitchBufL = FloatArray(grainSize)
        private val pitchBufR = FloatArray(grainSize)
        private var pitchWriteIdx = 0
        private var pitchPhase = 0.0

        // 4 parallel damped comb filters per channel (Schroeder/Freeverb-inspired primes)
        private val baseDelaysL = intArrayOf(1557, 1617, 1491, 1422)
        private val baseDelaysR = intArrayOf(1580, 1640, 1514, 1445)
        private val maxDelaysL = IntArray(4) { (baseDelaysL[it] * 1.25f * srScale).toInt().coerceAtLeast(64) }
        private val maxDelaysR = IntArray(4) { (baseDelaysR[it] * 1.25f * srScale).toInt().coerceAtLeast(64) }
        private val combL = Array(4) { FloatArray(maxDelaysL[it]) }
        private val combR = Array(4) { FloatArray(maxDelaysR[it]) }
        private val combIdxL = IntArray(4)
        private val combIdxR = IntArray(4)
        private val dampStoreL = FloatArray(4)
        private val dampStoreR = FloatArray(4)

        fun reset() {
            focusStft.reset()
            pitchBufL.fill(0f)
            pitchBufR.fill(0f)
            pitchWriteIdx = 0
            pitchPhase = 0.0
            for (c in 0 until 4) {
                combL[c].fill(0f)
                combR[c].fill(0f)
                combIdxL[c] = 0
                combIdxR[c] = 0
                dampStoreL[c] = 0f
                dampStoreR[c] = 0f
            }
        }

        fun processInPlace(
            samples: ShortArray,
            length: Int,
            state: OmniFxState,
            applyFocusStft: Boolean = true,
        ) {
            if (!state.enabled || (length < 2)) return
            val safeLen = length.coerceAtMost(samples.size)

            // 0) Audio Focus: real-time 2048-pt Hann 75%-overlap STFT runs FIRST (skipped when AI stem active)
            if (applyFocusStft && state.focusMode != AudioFocus.FULL) {
                focusStft.processInterleavedShortsInPlace(samples, safeLen, state.focusMode)
            } else {
                focusStft.processInterleavedShortsInPlace(samples, 0, AudioFocus.FULL)
            }

            val speed = OmniFxState.finiteOrDefault(state.playbackSpeed, 1.0f).coerceIn(0.65f, 1.35f)
            val pitchActive = abs(speed - 1.0f) >= 0.01f
            val wet = if (state.reverbMode == ReverbMode.OFF) {
                0f
            } else {
                OmniFxState.finiteOrDefault(state.reverbAmount, 0f).coerceIn(0f, 1f)
            }
            val reverbActive = wet > 0.01f
            if (!pitchActive && !reverbActive) return

            val dp = if (pitchActive) (1.0 - speed.toDouble()) / grainSize else 0.0
            val feedback = state.reverbMode.feedback.coerceIn(0f, 0.90f)
            val damp1 = state.reverbMode.damping.coerceIn(0f, 1f)
            val damp2 = 1f - damp1
            val scale = state.reverbMode.roomScale.coerceIn(0.25f, 1.25f)
            val dry = 1f - (wet * 0.45f)

            var i = 0
            while (i + 1 < safeLen) {
                var left = samples[i].toFloat()
                var right = samples[i + 1].toFloat()

                if (pitchActive) {
                    pitchBufL[pitchWriteIdx] = left
                    pitchBufR[pitchWriteIdx] = right

                    val p1 = OmniFxState.finiteOrDefault(pitchPhase, 0.0).coerceIn(0.0, 0.999999)
                    val p2 = if (p1 + 0.5 >= 1.0) p1 - 0.5 else p1 + 0.5

                    val s1 = sin(PI * p1)
                    val w1 = (s1 * s1).toFloat()
                    val w2 = 1f - w1

                    val delay1 = p1 * (grainSize - 2)
                    val delay2 = p2 * (grainSize - 2)

                    left = w1 * readInterpolated(pitchBufL, pitchWriteIdx, delay1) +
                        w2 * readInterpolated(pitchBufL, pitchWriteIdx, delay2)
                    right = w1 * readInterpolated(pitchBufR, pitchWriteIdx, delay1) +
                        w2 * readInterpolated(pitchBufR, pitchWriteIdx, delay2)

                    pitchWriteIdx = (pitchWriteIdx + 1) and grainMask
                    pitchPhase += dp
                    if (!pitchPhase.isFinite()) pitchPhase = 0.0
                    if (pitchPhase >= 1.0) pitchPhase -= 1.0
                    if (pitchPhase < 0.0) pitchPhase += 1.0
                }

                if (reverbActive) {
                    var accL = 0f
                    var accR = 0f
                    val inL = left * 0.28f
                    val inR = right * 0.28f

                    for (c in 0 until 4) {
                        val lenL = (baseDelaysL[c] * scale * srScale).toInt().coerceIn(32, maxDelaysL[c])
                        val idxL = combIdxL[c] % lenL
                        val outL = combL[c][idxL]
                        dampStoreL[c] = outL * damp2 + dampStoreL[c] * damp1
                        combL[c][idxL] = inL + dampStoreL[c] * feedback
                        combIdxL[c] = (idxL + 1) % lenL
                        accL += outL

                        val lenR = (baseDelaysR[c] * scale * srScale).toInt().coerceIn(32, maxDelaysR[c])
                        val idxR = combIdxR[c] % lenR
                        val outR = combR[c][idxR]
                        dampStoreR[c] = outR * damp2 + dampStoreR[c] * damp1
                        combR[c][idxR] = inR + dampStoreR[c] * feedback
                        combIdxR[c] = (idxR + 1) % lenR
                        accR += outR
                    }

                    left = left * dry + accL * wet * 0.55f
                    right = right * dry + accR * wet * 0.55f
                }

                samples[i] = OmniFxState.finiteOrDefault(left, 0f)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                samples[i + 1] = OmniFxState.finiteOrDefault(right, 0f)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                i += 2
            }
        }

        private fun readInterpolated(buffer: FloatArray, writeIdx: Int, delaySamples: Double): Float {
            val safeDelay = OmniFxState.finiteOrDefault(delaySamples, 0.0).coerceIn(0.0, (grainSize - 2).toDouble())
            var pos = writeIdx - safeDelay
            if (pos < 0.0) pos += grainSize
            val i0 = pos.toInt() and grainMask
            val i1 = (i0 + 1) and grainMask
            val frac = (pos - pos.toInt()).toFloat()
            return buffer[i0] + (buffer[i1] - buffer[i0]) * frac
        }
    }

    companion object {
        private const val TAG = "PrudhviAudioFx"
        private const val EFFECT_PRIORITY = 10
        private const val MAX_KNOWN_APP_SESSIONS = 32
        private const val MAX_SLEEP_MINUTES = 1440
        private const val RECOVERY_COOLDOWN_MS = 1500L
        const val GLOBAL_SESSION_ID = 0

        fun computeBandGainDb(
            bandIndex: Int,
            bandCount: Int,
            centerFreqHz: Float,
            state: OmniFxState,
        ): Float {
            val safe = state.sanitized()
            return if (centerFreqHz.isFinite() && (centerFreqHz > 0f)) {
                when {
                    centerFreqHz <= 250f -> safe.bassDb
                    centerFreqHz <= 4000f -> safe.midDb
                    else -> safe.trebleDb
                }
            } else {
                val ratio = if (bandCount > 1) bandIndex.toFloat() / (bandCount - 1) else 0.5f
                when {
                    ratio < 0.34f -> safe.bassDb
                    ratio < 0.67f -> safe.midDb
                    else -> safe.trebleDb
                }
            }
        }

        fun applySpatialMathInPlace(
            samples: ShortArray,
            length: Int,
            sampleRate: Int,
            phase: Double,
            state: OmniFxState,
        ): Double {
            val safePhase = OmniFxState.finiteOrDefault(phase, 0.0)
            val safe = state.sanitized()
            if (!safe.enabled || (!safe.eightD && (safe.surround3d <= 0)) || (length < 2)) return safePhase

            val safeLen = length.coerceAtMost(samples.size)
            var currentPhase = safePhase
            val phaseStep = if (safe.eightD) {
                (2.0 * PI * safe.eightDRate.coerceIn(0.05f, 2.0f)) / sampleRate.coerceAtLeast(1)
            } else {
                0.0
            }
            val width = 1.0 + (safe.surround3d.coerceIn(0, 1000) / 1000.0) * 1.2

            var i = 0
            while (i + 1 < safeLen) {
                var left = samples[i].toDouble()
                var right = samples[i + 1].toDouble()

                if (safe.surround3d > 0) {
                    val mid = 0.5 * (left + right)
                    val side = 0.5 * (left - right) * width
                    left = mid + side
                    right = mid - side
                }

                if (safe.eightD) {
                    val angle = (sin(currentPhase) + 1.0) * (PI / 4.0)
                    left *= cos(angle)
                    right *= sin(angle)
                    currentPhase += phaseStep
                    if (currentPhase >= 2.0 * PI) currentPhase -= 2.0 * PI
                    if (currentPhase < 0.0) currentPhase += 2.0 * PI
                }

                samples[i] = OmniFxState.finiteOrDefault(left, 0.0)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                samples[i + 1] = OmniFxState.finiteOrDefault(right, 0.0)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                i += 2
            }
            return currentPhase
        }
    }
}
