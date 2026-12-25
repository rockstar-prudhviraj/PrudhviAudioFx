@file:Suppress("DEPRECATION")

package com.omninewaudiofx.app.dsp

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import androidx.annotation.RequiresApi
import com.omninewaudiofx.app.model.ConnectedSession
import com.omninewaudiofx.app.model.FxRoutingMode
import com.omninewaudiofx.app.model.OmniFxState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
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
) {
    private data class SessionEffects(
        val equalizer: Equalizer?,
        val bassBoost: BassBoost?,
        val virtualizer: Virtualizer?,
        val loudness: LoudnessEnhancer?,
    )

    private val effectsMap = ConcurrentHashMap<Int, SessionEffects>()
    private val knownAppSessions = ConcurrentHashMap<Int, String>()

    @Volatile
    private var currentState: OmniFxState = OmniFxState()

    @Volatile
    private var globalMixFailed: Boolean = false

    @Volatile
    private var captureActive: Boolean = false

    private var mediaProjection: MediaProjection? = null
    private var captureJob: Job? = null
    private var sleepJob: Job? = null

    fun applyState(newState: OmniFxState) {
        val routingChanged = currentState.routingMode != newState.routingMode
        currentState = newState
        if (routingChanged || effectsMap.isEmpty()) {
            reconcileAttachments()
        } else {
            effectsMap.values.forEach { holder ->
                applyEffectsToHolder(holder, newState)
            }
        }
    }

    fun registerAppSession(sessionId: Int, packageName: String) {
        if (sessionId <= 0) return
        knownAppSessions[sessionId] = packageName.ifBlank { "unknown" }
        reconcileAttachments()
    }

    fun unregisterAppSession(sessionId: Int) {
        if (sessionId <= 0) return
        knownAppSessions.remove(sessionId)
        detachSessionInternal(sessionId)
        reconcileAttachments()
    }

    fun reconcileAttachments() {
        val mode = currentState.routingMode
        val appSessionIds = knownAppSessions.keys.sorted()

        when (mode) {
            FxRoutingMode.GLOBAL_MIX -> {
                val globalAttached = attachSessionInternal(GLOBAL_SESSION_ID)
                globalMixFailed = !globalAttached
                if (globalAttached) {
                    // Avoid double-processing apps when Session 0 is active.
                    effectsMap.keys.asSequence()
                        .filter { it > 0 }
                        .toList()
                        .forEach { detachSessionInternal(it) }
                } else {
                    // OEM/device rejected Session 0 -> auto-attach every known app session.
                    appSessionIds.forEach { attachSessionInternal(it) }
                    effectsMap.keys.asSequence()
                        .filter { (it > 0) && !knownAppSessions.containsKey(it) }
                        .toList()
                        .forEach { detachSessionInternal(it) }
                }
            }

            FxRoutingMode.AUTO_PER_APP -> {
                if (appSessionIds.isNotEmpty()) {
                    var anyAppAttached = false
                    appSessionIds.forEach { id ->
                        if (attachSessionInternal(id)) {
                            anyAppAttached = true
                        }
                    }
                    effectsMap.keys.asSequence()
                        .filter { (it > 0) && !knownAppSessions.containsKey(it) }
                        .toList()
                        .forEach { detachSessionInternal(it) }

                    globalMixFailed = if (anyAppAttached) {
                        detachSessionInternal(GLOBAL_SESSION_ID)
                        false
                    } else {
                        // Fall back to global mix if individual sessions failed.
                        !attachSessionInternal(GLOBAL_SESSION_ID)
                    }
                } else {
                    // No active session broadcasts -> cover all apps via Session 0.
                    globalMixFailed = !attachSessionInternal(GLOBAL_SESSION_ID)
                }
            }

            FxRoutingMode.DUAL -> {
                globalMixFailed = !attachSessionInternal(GLOBAL_SESSION_ID)
                appSessionIds.forEach { attachSessionInternal(it) }
                effectsMap.keys.asSequence()
                    .filter { (it > 0) && !knownAppSessions.containsKey(it) }
                    .toList()
                    .forEach { detachSessionInternal(it) }
            }
        }

        effectsMap.values.forEach { holder ->
            applyEffectsToHolder(holder, currentState)
        }
        notifySessions()
    }

    private fun attachSessionInternal(sessionId: Int): Boolean {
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

        return if ((eq != null) || (bass != null) || (virtualizer != null) || (loudness != null)) {
            val holder = SessionEffects(eq, bass, virtualizer, loudness)
            effectsMap[sessionId] = holder
            applyEffectsToHolder(holder, currentState)
            Log.d(
                TAG,
                "Attached DSP to session=$sessionId (eq=${eq != null}, bass=${bass != null}, " +
                    "virt=${virtualizer != null}, loud=${loudness != null})",
            )
            true
        } else {
            Log.w(TAG, "All effects failed to attach for session=$sessionId")
            false
        }
    }

    private fun detachSessionInternal(sessionId: Int) {
        effectsMap.remove(sessionId)?.let { (eq, bass, virtualizer, loudness) ->
            runCatching { eq?.release() }
            runCatching { bass?.release() }
            runCatching { virtualizer?.release() }
            runCatching { loudness?.release() }
            Log.d(TAG, "Detached DSP from session=$sessionId")
        }
    }

    private fun applyEffectsToHolder(holder: SessionEffects, state: OmniFxState) {
        val active = state.enabled

        holder.equalizer?.let { eq ->
            runCatching {
                eq.enabled = active
                val bands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minLevel = range[0].toInt()
                val maxLevel = range[1].toInt()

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
            }.onFailure {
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
                Log.w(TAG, "BassBoost update failed: ${it.message}")
            }
        }

        holder.virtualizer?.let { virt ->
            runCatching {
                val strength = state.surround3d.coerceIn(0, 1000).toShort()
                // Avoid stacking native Virtualizer on top of active playback capture widening.
                virt.enabled = active && !captureActive && (strength > 0)
                if (virt.strengthSupported) {
                    virt.setStrength(strength)
                }
            }.onFailure {
                Log.w(TAG, "Virtualizer update failed: ${it.message}")
            }
        }

        holder.loudness?.let { loudness ->
            runCatching {
                val gainMb = state.loudnessBoostMb.coerceIn(0, 1500)
                loudness.setTargetGain(gainMb)
                loudness.enabled = active && (gainMb > 0)
            }.onFailure {
                Log.w(TAG, "LoudnessEnhancer update failed: ${it.message}")
            }
        }
    }

    fun startSystemCapture(projection: MediaProjection): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            runCatching { projection.stop() }
            onCaptureStatusChanged(
                false,
                false,
                "8D System Capture requires Android 10 (API 29) or higher.",
            )
            return false
        }
        return startSystemCaptureApi29(projection)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun startSystemCaptureApi29(projection: MediaProjection): Boolean {
        stopSystemCapture()

        mediaProjection = projection
        projection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    stopSystemCapture()
                }
            },
            Handler(Looper.getMainLooper()),
        )

        captureActive = true
        onCaptureStatusChanged(true, false, null)
        // Re-apply effects so native Virtualizer yields to playback-capture widening.
        effectsMap.values.forEach { applyEffectsToHolder(it, currentState) }

        captureJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 44100
            val channelConfigIn = AudioFormat.CHANNEL_IN_STEREO
            val channelConfigOut = AudioFormat.CHANNEL_OUT_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT

            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfigIn, encoding)
                .coerceAtLeast(4096)

            val record = runCatching {
                createPlaybackCaptureRecord(
                    projection = projection,
                    sampleRate = sampleRate,
                    channelConfigIn = channelConfigIn,
                    encoding = encoding,
                    bufferSizeBytes = minBuf * 2,
                )
            }.getOrElse { error ->
                Log.e(TAG, "AudioRecord creation failed", error)
                captureActive = false
                onCaptureStatusChanged(
                    false,
                    false,
                    "Microphone/Audio capture permission required or unsupported on this device.",
                )
                return@launch
            }

            val track = runCatching {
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
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrElse { error ->
                Log.e(TAG, "AudioTrack creation failed", error)
                runCatching { record.release() }
                captureActive = false
                onCaptureStatusChanged(false, false, "AudioTrack failed: ${error.message}")
                return@launch
            }

            try {
                if ((record.state != AudioRecord.STATE_INITIALIZED) ||
                    (track.state != AudioTrack.STATE_INITIALIZED)
                ) {
                    onCaptureStatusChanged(false, false, "Audio capture stream failed to initialize.")
                    return@launch
                }

                record.startRecording()
                track.play()

                val shortBuf = ShortArray(minBuf / 2)
                var phase = 0.0
                var silentBuffers = 0
                var reportedBlocked = false

                while (isActive && (record.recordingState == AudioRecord.RECORDSTATE_RECORDING)) {
                    val read = record.read(shortBuf, 0, shortBuf.size)
                    if (read < 0) {
                        Log.w(TAG, "AudioRecord.read returned error=$read; stopping capture")
                        onCaptureStatusChanged(true, false, "Capture interrupted (code $read).")
                        break
                    }
                    if (read > 1) {
                        var hasSignal = false
                        for (idx in 0 until read step 16) {
                            if (abs(shortBuf[idx].toInt()) > 2) {
                                hasSignal = true
                                break
                            }
                        }

                        if (!hasSignal) {
                            silentBuffers++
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

                        phase = applySpatialMathInPlace(
                            samples = shortBuf,
                            length = read,
                            sampleRate = sampleRate,
                            phase = phase,
                            state = currentState,
                        )
                        track.write(shortBuf, 0, read)
                    }
                }
            } finally {
                captureActive = false
                runCatching { record.stop() }
                runCatching { record.release() }
                runCatching { track.stop() }
                runCatching { track.release() }
                effectsMap.values.forEach { applyEffectsToHolder(it, currentState) }
                onCaptureStatusChanged(false, false, null)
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
        captureJob?.cancel()
        captureJob = null
        val projection = mediaProjection
        mediaProjection = null
        if (projection != null) {
            runCatching { projection.stop() }
        }
        if (captureActive) {
            captureActive = false
            effectsMap.values.forEach { applyEffectsToHolder(it, currentState) }
        }
        onCaptureStatusChanged(false, false, null)
    }

    fun startSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        sleepJob = null
        if (minutes <= 0) {
            onSleepRemainingChanged(0)
            return
        }
        var remainingSeconds = minutes * 60
        onSleepRemainingChanged(remainingSeconds)
        sleepJob = scope.launch {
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
    }

    fun activeSessionIds(): List<Int> = effectsMap.keys.sorted()

    fun knownSessions(): List<ConnectedSession> =
        knownAppSessions.entries
            .map { (id, pkg) -> ConnectedSession(sessionId = id, packageName = pkg) }
            .sortedBy { (sessionId) -> sessionId }

    fun isGlobalMixFailed(): Boolean = globalMixFailed

    private fun notifySessions() {
        onSessionsChanged(activeSessionIds(), knownSessions(), globalMixFailed)
    }

    fun releaseAll() {
        sleepJob?.cancel()
        sleepJob = null
        onSleepRemainingChanged(0)
        stopSystemCapture()
        effectsMap.keys.toList().forEach { detachSessionInternal(it) }
        knownAppSessions.clear()
        notifySessions()
    }

    companion object {
        private const val TAG = "prudhviaudiofx"
        private const val EFFECT_PRIORITY = 10
        const val GLOBAL_SESSION_ID = 0

        fun computeBandGainDb(
            bandIndex: Int,
            bandCount: Int,
            centerFreqHz: Float,
            state: OmniFxState,
        ): Float {
            return if (centerFreqHz > 0f) {
                when {
                    centerFreqHz <= 250f -> state.bassDb
                    centerFreqHz <= 4000f -> state.midDb
                    else -> state.trebleDb
                }
            } else {
                val ratio = if (bandCount > 1) bandIndex.toFloat() / (bandCount - 1) else 0.5f
                when {
                    ratio < 0.34f -> state.bassDb
                    ratio < 0.67f -> state.midDb
                    else -> state.trebleDb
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
            if (!state.enabled || (!state.eightD && (state.surround3d <= 0))) return phase

            var currentPhase = phase
            val phaseStep = if (state.eightD) {
                (2.0 * PI * state.eightDRate.coerceIn(0.05f, 2.0f)) / sampleRate.coerceAtLeast(1)
            } else {
                0.0
            }
            val width = 1.0 + (state.surround3d.coerceIn(0, 1000) / 1000.0) * 1.2

            var i = 0
            while (i + 1 < length) {
                var left = samples[i].toDouble()
                var right = samples[i + 1].toDouble()

                if (state.surround3d > 0) {
                    val mid = 0.5 * (left + right)
                    val side = 0.5 * (left - right) * width
                    left = mid + side
                    right = mid - side
                }

                if (state.eightD) {
                    val angle = (sin(currentPhase) + 1.0) * (PI / 4.0)
                    left *= cos(angle)
                    right *= sin(angle)
                    currentPhase += phaseStep
                    if (currentPhase >= 2.0 * PI) currentPhase -= 2.0 * PI
                }

                samples[i] = left.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                samples[i + 1] = right.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                i += 2
            }
            return currentPhase
        }
    }
}
