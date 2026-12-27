package com.prudhviaudiofx.app.ai

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.prudhviaudiofx.app.dsp.StereoRingBuffer
import com.prudhviaudiofx.app.dsp.StreamingResampler
import com.prudhviaudiofx.app.model.AudioFocus
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.PI
import kotlin.math.sqrt

/**
 * Glitch-free real-time streaming UVR-MDX-NET separator for Android System Capture.
 *
 * Ports ALL 5 verified Windows v1.2 fixes:
 * 1) 0.74s (12.5%) raised-cosine sliding overlap-add removes MDX chunk-edge bleed.
 * 2) Pre-buffered steady-state cushion prevents underruns & multi-second time-jumps.
 * 3) Exact 4-channel locked `[inst, voc]` StreamingResampler + pending output queues -> 0-sample drift!
 * 4) Sustained-silence auto-flush (2.0s) clears stale buffers on Pause/track change.
 * 5) Silence fast-path, bounded ring buffers, and 3-strike 15s error cooldown (STFT fallback).
 */
class LiveAiSeparator(
    private val contextProvider: (() -> Context)? = null,
    private val statusCallback: ((tag: String, message: String) -> Unit)? = null,
    private val inferFn: ((left: FloatArray, right: FloatArray) -> Pair<FloatArray, FloatArray>)? = null,
    private val prebufferInflightMs: Long = PREBUFFER_INFLIGHT_MS,
) {
    private val lock = Any()
    private val stopFlag = AtomicBoolean(false)
    private val cancelDownloadFlag = AtomicBoolean(false)
    private val workerWake = Semaphore(0)

    @Volatile
    private var active = false
    private var workerThread: Thread? = null

    private val inRing = StereoRingBuffer(MAX_BUF_FRAMES)
    private val instRing = StereoRingBuffer(MAX_BUF_FRAMES)
    private val vocRing = StereoRingBuffer(MAX_BUF_FRAMES)

    private var inHistory: FloatArray? = null // interleaved stereo OVERLAP_FRAMES
    private var prevInstTail: FloatArray? = null
    private var prevVocTail: FloatArray? = null

    private val inResampler = StreamingResampler(44100, AiStemSeparator.MODEL_SR, channels = 2)
    private val outResampler = StreamingResampler(AiStemSeparator.MODEL_SR, 44100, channels = 4)
    private var instPending = FloatArray(0) // interleaved stereo @ native sampleRate
    private var vocPending = FloatArray(0)

    private var wasUsingAi = false
    private var workerBusy = false
    private var workerStartedMs = 0L
    private var silenceAccumSec = 0.0

    private var lastMode = "idle"
    private var lastRtf = 0.0
    private var chunksDone = 0
    private var underruns = 0
    private var consecErrors = 0
    @Volatile
    private var backoffUntilMs = 0L
    @Volatile
    private var cachedPowerManager: PowerManager? = null
    @Volatile
    private var lastThermalCheckMs = 0L
    @Volatile
    private var cachedThermalStatus = 0
    private var stateGen = 0

    val statusTag: String
        get() = synchronized(lock) { lastMode }

    val chunksProcessed: Int
        get() = synchronized(lock) { chunksDone }

    val underrunCount: Int
        get() = synchronized(lock) { underruns }

    val isAvailable: Boolean
        get() = inferFn != null || AiStemSeparator.isOrtAvailable()

    val isModelCached: Boolean
        get() = inferFn != null || (contextProvider?.let { AiStemSeparator.isModelReady(it()) } ?: false)

    private fun emitStatus(tag: String, message: String) {
        val changed = synchronized(lock) {
            val diff = tag != lastMode
            lastMode = tag
            diff
        }
        if (changed) {
            runCatching { statusCallback?.invoke(tag, message) }
        }
    }

    fun start() {
        if (!isAvailable) {
            emitStatus("ai_unavailable", "ONNX Runtime unavailable — using live STFT")
            return
        }
        synchronized(lock) {
            active = true
            stopFlag.set(false)
            cancelDownloadFlag.set(false)
            if (workerThread?.isAlive == true) return
            workerThread = Thread(::workerLoop, "LiveAiWorker").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY - 1
                start()
            }
        }
    }

    fun reset(deactivate: Boolean = false) {
        synchronized(lock) {
            stateGen++
            inRing.clear()
            instRing.clear()
            vocRing.clear()
            inHistory = null
            prevInstTail = null
            prevVocTail = null
            inResampler.reset()
            outResampler.reset()
            instPending = FloatArray(0)
            vocPending = FloatArray(0)
            wasUsingAi = false
            chunksDone = 0
            silenceAccumSec = 0.0
            if (deactivate) {
                active = false
            }
        }
        if (deactivate) {
            emitStatus("idle", "")
        }
    }

    fun onInputSilence(elapsedSec: Double) {
        if (elapsedSec <= 0.0) return
        val flushed = synchronized(lock) {
            if (!active) return@synchronized false
            if (!wasUsingAi && inRing.sizeFrames == 0 && instRing.sizeFrames == 0) {
                return@synchronized false
            }
            silenceAccumSec += elapsedSec
            if (silenceAccumSec >= SILENCE_FLUSH_SEC) {
                stateGen++
                inRing.clear()
                instRing.clear()
                vocRing.clear()
                inHistory = null
                prevInstTail = null
                prevVocTail = null
                inResampler.reset()
                outResampler.reset()
                instPending = FloatArray(0)
                vocPending = FloatArray(0)
                wasUsingAi = false
                chunksDone = 0
                silenceAccumSec = 0.0
                true
            } else {
                false
            }
        }
        if (flushed) {
            emitStatus("ai_buffering", "Paused — AI buffer cleared for next track")
        }
    }

    fun shutdown() {
        stopFlag.set(true)
        cancelDownloadFlag.set(true)
        val th: Thread?
        synchronized(lock) {
            active = false
            th = workerThread
            workerThread = null
        }
        workerWake.release()
        if (th != null && th.isAlive && th !== Thread.currentThread()) {
            runCatching { th.join(2500L) }
        }
        synchronized(lock) {
            inRing.clear()
            instRing.clear()
            vocRing.clear()
            inHistory = null
            prevInstTail = null
            prevVocTail = null
            inResampler.reset()
            outResampler.reset()
            instPending = FloatArray(0)
            vocPending = FloatArray(0)
            lastMode = "idle"
        }
    }

    /**
     * Non-blocking capture-thread entry point for interleaved stereo 16-bit PCM.
     * Returns `true` when AI stem output replaced `samples`, or `false` to fall back to live STFT.
     */
    fun processInterleavedShortsInPlace(
        samples: ShortArray,
        length: Int,
        sampleRate: Int,
        focusMode: AudioFocus,
    ): Boolean {
        val frames = length.coerceIn(0, samples.size) / 2
        if (frames <= 0) return false

        val floats = FloatArray(frames * 2)
        val invShort = 1f / 32768f
        for (i in 0 until frames * 2) {
            floats[i] = samples[i].toFloat() * invShort
        }
        val used = processStereoFloatsInPlace(floats, frames, sampleRate, focusMode)
        if (used) {
            for (i in 0 until frames * 2) {
                val v = floats[i] * 32767f
                samples[i] = if (v.isFinite()) {
                    v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                } else {
                    0
                }
            }
        }
        return used
    }

    /**
     * Non-blocking entry point for interleaved stereo float32 PCM (`frameCount` frames).
     * Returns `true` if AI stem audio replaced `stereoFloats[0 until frameCount*2]`.
     */
    fun processStereoFloatsInPlace(
        stereoFloats: FloatArray,
        frameCount: Int,
        sampleRate: Int,
        focusMode: AudioFocus,
    ): Boolean {
        if (!isAvailable) {
            emitStatus("ai_unavailable", "Using live 2048-pt STFT")
            return false
        }
        val nowMs = nowElapsedMs()
        if (nowMs < backoffUntilMs) {
            emitStatus("ai_fallback", "AI cooling down — live 2048-pt STFT active")
            return false
        }

        val inFrames = frameCount.coerceIn(0, stereoFloats.size / 2)
        if (inFrames <= 0) return false

        // Thermal protection (Android 10+): throttled to once every 2s to avoid real-time Binder IPC jitter
        val ctx = contextProvider?.invoke()
        if (ctx != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if ((nowMs - lastThermalCheckMs) >= THERMAL_CHECK_INTERVAL_MS) {
                lastThermalCheckMs = nowMs
                cachedThermalStatus = runCatching {
                    val pm = cachedPowerManager ?: (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.also {
                        cachedPowerManager = it
                    }
                    pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
                }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
            }
            if (cachedThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
                backoffUntilMs = nowMs + 20_000L
                reset(deactivate = false)
                emitStatus("ai_thermal", "Device warm — switched to cool STFT focus")
                return false
            }
        }

        // True RMS silence fast-path: skip pushing/inferring silence when idle
        var sumSq = 0.0
        val totalElems = inFrames * 2
        for (i in 0 until totalElems) {
            val v = finiteClamp(stereoFloats[i]).toDouble()
            sumSq += v * v
        }
        val rms = sqrt(sumSq / totalElems.coerceAtLeast(1))
        if (rms < SILENCE_RMS_THRESH) {
            val wasIdle = synchronized(lock) { !wasUsingAi && instRing.sizeFrames == 0 }
            if (wasIdle) {
                onInputSilence(inFrames.toDouble() / sampleRate.coerceAtLeast(1).toDouble())
                return false
            }
        }

        start()

        val in44k: FloatArray
        val inst44k: FloatArray?
        val voc44k: FloatArray?
        val enteringAi: Boolean
        val useAi: Boolean
        val srRatio = AiStemSeparator.MODEL_SR.toDouble() / sampleRate.coerceAtLeast(1).toDouble()
        val estNeed44k = ceil(inFrames * srRatio).toInt().coerceAtLeast(1)

        var shouldWakeWorker = false

        synchronized(lock) {
            inResampler.configure(sampleRate, AiStemSeparator.MODEL_SR)
            if (outResampler.configure(AiStemSeparator.MODEL_SR, sampleRate)) {
                instPending = FloatArray(0)
                vocPending = FloatArray(0)
            }
            in44k = inResampler.process(stereoFloats, inFrames)

            silenceAccumSec = 0.0
            inRing.push(in44k, in44k.size / 2)
            val needIn = if (inHistory == null) AiStemSeparator.CHUNK_SIZE else AiStemSeparator.HOP_FRAMES
            if (inRing.sizeFrames >= needIn) {
                shouldWakeWorker = true
            }

            val pendingLen = instPending.size / 2
            val shortfall = (inFrames - pendingLen).coerceAtLeast(0)
            val popNeed = if (shortfall > 0) ceil(shortfall * srRatio).toInt() + 2 else 0
            val readyLen = instRing.sizeFrames

            if (!wasUsingAi) {
                val inflightOk = workerBusy && (nowMs - workerStartedMs) >= prebufferInflightMs
                val canStart = chunksDone >= 1 &&
                    readyLen >= maxOf(estNeed44k + 2, AiStemSeparator.HOP_FRAMES - 1024) &&
                    (chunksDone >= 2 || inflightOk)
                if (canStart) {
                    wasUsingAi = true
                    enteringAi = true
                    useAi = true
                    if (popNeed > 0) {
                        val k = min(popNeed, readyLen)
                        inst44k = instRing.pop(k)
                        voc44k = vocRing.pop(k)
                    } else {
                        inst44k = null
                        voc44k = null
                    }
                } else {
                    enteringAi = false
                    useAi = false
                    inst44k = null
                    voc44k = null
                }
            } else {
                enteringAi = false
                if (shortfall == 0) {
                    useAi = true
                    inst44k = null
                    voc44k = null
                } else if (readyLen >= ceil(shortfall * srRatio).toInt().coerceAtLeast(1)) {
                    useAi = true
                    val k = min(popNeed, readyLen)
                    inst44k = instRing.pop(k)
                    voc44k = vocRing.pop(k)
                } else {
                    underruns++
                    wasUsingAi = false
                    outResampler.reset()
                    instPending = FloatArray(0)
                    vocPending = FloatArray(0)
                    useAi = false
                    inst44k = null
                    voc44k = null
                }
            }

            if (useAi && inst44k != null && voc44k != null) {
                val n = min(inst44k.size / 2, voc44k.size / 2)
                if (n > 0) {
                    val stacked = FloatArray(n * 4)
                    for (i in 0 until n) {
                        stacked[i * 4] = finiteClamp(inst44k[i * 2])
                        stacked[i * 4 + 1] = finiteClamp(inst44k[i * 2 + 1])
                        stacked[i * 4 + 2] = finiteClamp(voc44k[i * 2])
                        stacked[i * 4 + 3] = finiteClamp(voc44k[i * 2 + 1])
                    }
                    val resampled = outResampler.process(stacked, n)
                    val outN = resampled.size / 4
                    if (outN > 0) {
                        val oldN = instPending.size / 2
                        val newInst = FloatArray((oldN + outN) * 2)
                        val newVoc = FloatArray((oldN + outN) * 2)
                        if (oldN > 0) {
                            System.arraycopy(instPending, 0, newInst, 0, oldN * 2)
                            System.arraycopy(vocPending, 0, newVoc, 0, oldN * 2)
                        }
                        for (i in 0 until outN) {
                            newInst[(oldN + i) * 2] = resampled[i * 4]
                            newInst[(oldN + i) * 2 + 1] = resampled[i * 4 + 1]
                            newVoc[(oldN + i) * 2] = resampled[i * 4 + 2]
                            newVoc[(oldN + i) * 2 + 1] = resampled[i * 4 + 3]
                        }
                        instPending = newInst
                        vocPending = newVoc
                    }
                }
            }

            if (useAi) {
                val origBlock = if (enteringAi) stereoFloats.copyOf(inFrames * 2) else null
                val avail = instPending.size / 2
                val take = min(inFrames, avail)

                // Instant 0 ms stem selection at native sample rate
                for (i in 0 until take) {
                    val il = instPending[i * 2]
                    val ir = instPending[i * 2 + 1]
                    val vl = vocPending[i * 2]
                    val vr = vocPending[i * 2 + 1]
                    when (focusMode) {
                        AudioFocus.VOICE_ONLY -> {
                            stereoFloats[i * 2] = vl
                            stereoFloats[i * 2 + 1] = vr
                        }
                        AudioFocus.MUSIC_ONLY -> {
                            val mid = 0.5f * (il + ir)
                            val side = 0.5f * (il - ir) * 1.18f
                            stereoFloats[i * 2] = (mid + side).coerceIn(-1f, 1f)
                            stereoFloats[i * 2 + 1] = (mid - side).coerceIn(-1f, 1f)
                        }
                        else -> {
                            stereoFloats[i * 2] = il
                            stereoFloats[i * 2 + 1] = ir
                        }
                    }
                }
                if (take < inFrames) {
                    // Rare edge-hold guard on final sample
                    val holdL = if (take > 0) stereoFloats[(take - 1) * 2] else 0f
                    val holdR = if (take > 0) stereoFloats[(take - 1) * 2 + 1] else 0f
                    for (i in take until inFrames) {
                        stereoFloats[i * 2] = holdL
                        stereoFloats[i * 2 + 1] = holdR
                    }
                }

                // Shift pending queues cleanly
                val rem = avail - take
                if (rem > 0) {
                    instPending = instPending.copyOfRange(take * 2, avail * 2)
                    vocPending = vocPending.copyOfRange(take * 2, avail * 2)
                } else {
                    instPending = FloatArray(0)
                    vocPending = FloatArray(0)
                }

                if (origBlock != null && inFrames >= 16) {
                    val fadeN = min(inFrames, (sampleRate * 0.020).toInt().coerceAtLeast(16))
                    for (i in 0 until fadeN) {
                        val w = (0.5 * (1.0 - cos(PI * i.toDouble() / (fadeN - 1).coerceAtLeast(1)))).toFloat()
                        stereoFloats[i * 2] = origBlock[i * 2] * (1f - w) + stereoFloats[i * 2] * w
                        stereoFloats[i * 2 + 1] = origBlock[i * 2 + 1] * (1f - w) + stereoFloats[i * 2 + 1] * w
                    }
                }
            }
        }

        if (shouldWakeWorker) {
            workerWake.release()
        }

        if (!useAi) {
            val tag = if (!isModelCached) "ai_downloading" else "ai_buffering"
            val msg = if (!isModelCached) {
                "Downloading AI model (66 MB, one-time)..."
            } else {
                "AI warming up (~11s studio buffer) — instant STFT active"
            }
            emitStatus(tag, msg)
            return false
        }

        emitStatus("ai_live", "AI Live (UVR-MDX-NET, 0.74s overlap)")
        return true
    }

    private fun workerLoop() {
        while (!stopFlag.get()) {
            var gen = 0
            var mixInterleaved: FloatArray? = null

            synchronized(lock) {
                val isFirst = inHistory == null
                val needIn = if (isFirst) AiStemSeparator.CHUNK_SIZE else AiStemSeparator.HOP_FRAMES
                if (active && inRing.sizeFrames >= needIn) {
                    gen = stateGen
                    val fresh = inRing.pop(needIn)
                    mixInterleaved = if (isFirst) {
                        fresh
                    } else {
                        val hist = inHistory!!
                        val combined = FloatArray(AiStemSeparator.CHUNK_SIZE * 2)
                        System.arraycopy(hist, 0, combined, 0, OVERLAP_FRAMES * 2)
                        System.arraycopy(fresh, 0, combined, OVERLAP_FRAMES * 2, AiStemSeparator.HOP_FRAMES * 2)
                        combined
                    }
                    inHistory = mixInterleaved.copyOfRange(
                        (AiStemSeparator.CHUNK_SIZE - OVERLAP_FRAMES) * 2,
                        AiStemSeparator.CHUNK_SIZE * 2,
                    )
                    workerBusy = true
                    workerStartedMs = nowElapsedMs()
                }
            }

            val mix = mixInterleaved
            if (mix == null) {
                if (!stopFlag.get()) {
                    runCatching { workerWake.tryAcquire(60L, TimeUnit.MILLISECONDS) }
                }
                continue
            }

            try {
                // Silence fast-path: skip ONNX inference when apps are silent/paused
                var sumSq = 0.0
                var i = 0
                while (i < mix.size) {
                    val v = mix[i].toDouble()
                    sumSq += v * v
                    i += 4 // stride 4 for cheap fast RMS estimate
                }
                val rms = sqrt(sumSq / ((mix.size / 4).coerceAtLeast(1)))
                if (!rms.isFinite() || rms < SILENCE_RMS_THRESH) {
                    val zeros = FloatArray(AiStemSeparator.HOP_FRAMES * 2)
                    synchronized(lock) {
                        if (gen == stateGen && active) {
                            instRing.push(zeros, AiStemSeparator.HOP_FRAMES)
                            vocRing.push(zeros, AiStemSeparator.HOP_FRAMES)
                            prevInstTail = null
                            prevVocTail = null
                            lastRtf = 0.0
                            chunksDone++
                        }
                    }
                    continue
                }

                val mixL = FloatArray(AiStemSeparator.CHUNK_SIZE)
                val mixR = FloatArray(AiStemSeparator.CHUNK_SIZE)
                for (f in 0 until AiStemSeparator.CHUNK_SIZE) {
                    mixL[f] = mix[f * 2]
                    mixR[f] = mix[f * 2 + 1]
                }

                val t0 = System.nanoTime()
                val (instL, instR) = if (inferFn != null) {
                    inferFn.invoke(mixL, mixR)
                } else {
                    val ctx = contextProvider?.invoke()
                        ?: throw IllegalStateException("Android context unavailable")
                    emitStatus(
                        if (!AiStemSeparator.isModelReady(ctx)) "ai_downloading" else "ai_buffering",
                        "Loading AI Stem Engine (UVR-MDX-NET)...",
                    )
                    AiStemSeparator.runChunk(ctx, mixL, mixR, cancelDownloadFlag)
                }
                val elapsedSec = (System.nanoTime() - t0) / 1.0e9
                if (instL.size < AiStemSeparator.CHUNK_SIZE || instR.size < AiStemSeparator.CHUNK_SIZE) {
                    throw IllegalStateException("AI returned incomplete audio chunk (${instL.size}, ${instR.size})")
                }

                val instChunk = FloatArray(AiStemSeparator.CHUNK_SIZE * 2)
                val vocChunk = FloatArray(AiStemSeparator.CHUNK_SIZE * 2)
                for (f in 0 until AiStemSeparator.CHUNK_SIZE) {
                    val il = finiteClamp(instL[f])
                    val ir = finiteClamp(instR[f])
                    instChunk[f * 2] = il
                    instChunk[f * 2 + 1] = ir
                    vocChunk[f * 2] = (mixL[f] - il).coerceIn(-1f, 1f)
                    vocChunk[f * 2 + 1] = (mixR[f] - ir).coerceIn(-1f, 1f)
                }

                synchronized(lock) {
                    if (gen != stateGen || !active) continue
                    val prevI = prevInstTail
                    val prevV = prevVocTail
                    val emitInst = FloatArray(AiStemSeparator.HOP_FRAMES * 2)
                    val emitVoc = FloatArray(AiStemSeparator.HOP_FRAMES * 2)

                    if (prevI != null && prevV != null) {
                        for (f in 0 until OVERLAP_FRAMES) {
                            val w = OVERLAP_RAMP[f]
                            val om = 1f - w
                            emitInst[f * 2] = prevI[f * 2] * om + instChunk[f * 2] * w
                            emitInst[f * 2 + 1] = prevI[f * 2 + 1] * om + instChunk[f * 2 + 1] * w
                            emitVoc[f * 2] = prevV[f * 2] * om + vocChunk[f * 2] * w
                            emitVoc[f * 2 + 1] = prevV[f * 2 + 1] * om + vocChunk[f * 2 + 1] * w
                        }
                        System.arraycopy(
                            instChunk,
                            OVERLAP_FRAMES * 2,
                            emitInst,
                            OVERLAP_FRAMES * 2,
                            (AiStemSeparator.HOP_FRAMES - OVERLAP_FRAMES) * 2,
                        )
                        System.arraycopy(
                            vocChunk,
                            OVERLAP_FRAMES * 2,
                            emitVoc,
                            OVERLAP_FRAMES * 2,
                            (AiStemSeparator.HOP_FRAMES - OVERLAP_FRAMES) * 2,
                        )
                    } else {
                        System.arraycopy(instChunk, 0, emitInst, 0, AiStemSeparator.HOP_FRAMES * 2)
                        System.arraycopy(vocChunk, 0, emitVoc, 0, AiStemSeparator.HOP_FRAMES * 2)
                    }

                    prevInstTail = instChunk.copyOfRange(
                        AiStemSeparator.HOP_FRAMES * 2,
                        AiStemSeparator.CHUNK_SIZE * 2,
                    )
                    prevVocTail = vocChunk.copyOfRange(
                        AiStemSeparator.HOP_FRAMES * 2,
                        AiStemSeparator.CHUNK_SIZE * 2,
                    )
                    instRing.push(emitInst, AiStemSeparator.HOP_FRAMES)
                    vocRing.push(emitVoc, AiStemSeparator.HOP_FRAMES)
                    lastRtf = elapsedSec / (AiStemSeparator.HOP_FRAMES.toDouble() / AiStemSeparator.MODEL_SR.toDouble())
                    chunksDone++
                    consecErrors = 0
                }
            } catch (t: Throwable) {
                if (stopFlag.get()) return
                val errCount: Int
                synchronized(lock) {
                    consecErrors++
                    errCount = consecErrors
                    if (consecErrors >= 3) {
                        backoffUntilMs = nowElapsedMs() + 15_000L
                        consecErrors = 0
                    }
                }
                Log.w(TAG, "Live AI worker error (#$errCount): ${t.message}")
                if (errCount >= 3) {
                    reset(deactivate = false)
                    emitStatus("ai_fallback", "AI paused temporarily — live STFT active")
                    runCatching { Thread.sleep(1000L) }
                } else {
                    runCatching { Thread.sleep(250L) }
                }
            } finally {
                synchronized(lock) {
                    workerBusy = false
                }
            }
        }
    }

    private fun nowElapsedMs(): Long = runCatching {
        SystemClock.elapsedRealtime()
    }.getOrElse { System.currentTimeMillis() }

    companion object {
        private const val TAG = "PrudhviAudioFx"
        const val OVERLAP_FRAMES = AiStemSeparator.OVERLAP_FRAMES
        private const val MAX_BUF_FRAMES = AiStemSeparator.HOP_FRAMES * 4
        private const val SILENCE_RMS_THRESH = 1.0e-4
        private const val SILENCE_FLUSH_SEC = 2.0
        private const val PREBUFFER_INFLIGHT_MS = 550L
        private const val THERMAL_CHECK_INTERVAL_MS = 2_000L

        private val OVERLAP_RAMP = FloatArray(OVERLAP_FRAMES) { i ->
            (0.5 * (1.0 - cos(PI * i.toDouble() / (OVERLAP_FRAMES - 1).coerceAtLeast(1)))).toFloat()
        }

        private fun finiteClamp(v: Float): Float = if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f
    }
}
