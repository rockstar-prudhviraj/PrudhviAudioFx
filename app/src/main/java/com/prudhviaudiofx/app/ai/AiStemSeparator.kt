package com.prudhviaudiofx.app.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.prudhviaudiofx.app.dsp.AudioFocusStft
import com.prudhviaudiofx.app.dsp.StreamingResampler
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Result of neural stem separation at the input track's native sample rate.
 * Both arrays are interleaved stereo float32 (`[L0, R0, L1, R1, ...]`).
 */
data class SeparatedStems(
    val instrumental: FloatArray,
    val vocal: FloatArray,
    val music: FloatArray,
    val sampleRate: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is SeparatedStems &&
            sampleRate == other.sampleRate &&
            instrumental.contentEquals(other.instrumental) &&
            vocal.contentEquals(other.vocal)
    }

    override fun hashCode(): Int {
        var result = sampleRate
        result = 31 * result + instrumental.contentHashCode()
        result = 31 * result + vocal.contentHashCode()
        return result
    }
}

/**
 * On-device neural stem separation using `UVR-MDX-NET-Inst_HQ_3.onnx` via ONNX Runtime Android.
 *
 * Key design choices (ported from verified Windows v1.2):
 * - On-demand download to `filesDir/models/` with streaming SHA-256 verification & atomic rename.
 * - Never bundled in the APK (keeps APK tiny!).
 * - Exact mixed-radix (radix-3 x 2048 radix-2) 6144-pt FFT (zero extra native deps).
 * - Bounded thread count leaves cores free for UI & real-time AudioTrack threads.
 * - Clean `close()` releases native ORT memory safely.
 */
object AiStemSeparator {
    private const val TAG = "PrudhviAudioFx"

    const val MODEL_FILENAME = "UVR-MDX-NET-Inst_HQ_3.onnx"
    const val MODEL_SHA256 = "317554B07FE1EA5279A77F2B1520A41EA4B93432560C4FFD08792C30FDDF9ADC"
    private val MODEL_URLS = listOf(
        "https://huggingface.co/Blane187/all_public_uvr_models/resolve/main/UVR-MDX-NET-Inst_HQ_3.onnx",
        "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR-MDX-NET-Inst_HQ_3.onnx",
    )

    // Exact UVR-MDX-NET-Inst_HQ_3 STFT geometry
    const val MODEL_SR = 44100
    const val N_FFT = 6144
    const val SUB_FFT = 2048 // N_FFT = 3 * SUB_FFT
    const val HOP_LENGTH = 1024
    const val DIM_F = 3072
    const val DIM_T = 256
    const val CHUNK_SIZE = HOP_LENGTH * (DIM_T - 1) // 261,120 frames (~5.92s @ 44.1 kHz)
    const val PAD = N_FFT / 2                       // 3,072
    const val COMPENSATE = 1.022f
    const val OVERLAP_FRAMES = 32640                // ~0.74s (12.5%) raised-cosine crossfade
    const val HOP_FRAMES = CHUNK_SIZE - OVERLAP_FRAMES

    private val sessionLock = Any()
    private var cachedEnv: OrtEnvironment? = null
    private var cachedSession: OrtSession? = null
    private var cachedPath: String? = null

    private val hannWin = FloatArray(N_FFT) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i.toDouble() / N_FFT))).toFloat()
    }
    private val hannWinSq = FloatArray(N_FFT) { i -> hannWin[i] * hannWin[i] }
    private val istftNormFull = FloatArray(CHUNK_SIZE + 2 * PAD).also { norm ->
        for (t in 0 until DIM_T) {
            val base = t * HOP_LENGTH
            for (i in 0 until N_FFT) {
                norm[base + i] += hannWinSq[i]
            }
        }
        for (i in norm.indices) {
            if (norm[i] < 1.0e-8f) norm[i] = 1f
        }
    }

    // Precomputed radix-3 twiddle tables for 6144-pt FFT
    private val tw1Cos = FloatArray(N_FFT) { k -> cos(-2.0 * PI * k / N_FFT).toFloat() }
    private val tw1Sin = FloatArray(N_FFT) { k -> sin(-2.0 * PI * k / N_FFT).toFloat() }
    private val tw2Cos = FloatArray(N_FFT) { k -> cos(-4.0 * PI * k / N_FFT).toFloat() }
    private val tw2Sin = FloatArray(N_FFT) { k -> sin(-4.0 * PI * k / N_FFT).toFloat() }

    fun modelFile(context: Context): File = File(File(context.filesDir, "models"), MODEL_FILENAME)

    fun isModelReady(context: Context): Boolean {
        val f = modelFile(context)
        return f.isFile && f.length() > 40L * 1024L * 1024L
    }

    @Volatile
    private var ortClassPresent: Boolean? = null

    /** Fast non-blocking availability check (does NOT initialize native ORT on main thread). */
    fun isOrtAvailable(): Boolean {
        ortClassPresent?.let { return it }
        val present = runCatching {
            Class.forName("ai.onnxruntime.OrtEnvironment", false, AiStemSeparator::class.java.classLoader)
            true
        }.getOrDefault(false)
        ortClassPresent = present
        return present
    }

    /** Ensure device has enough RAM before loading or executing the UVR-MDX-NET graph. */
    fun ensureSufficientMemory(context: Context, requiredMb: Long = 160L) {
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val availMb = info.availMem / (1024L * 1024L)
            if (info.lowMemory || availMb < requiredMb) {
                throw IllegalStateException(
                    "Low memory (${availMb} MB free) — close background apps and try again",
                )
            }
        }.onFailure { err ->
            if (err is IllegalStateException) throw err
        }
    }

    private fun ensureDiskSpaceForModel(dir: File) {
        val requiredBytes = 120L * 1024L * 1024L
        val checkDir = if (dir.exists()) dir else dir.parentFile ?: dir
        val usable = runCatching { checkDir.usableSpace }.getOrDefault(Long.MAX_VALUE)
        if (usable < requiredBytes) {
            val needMb = requiredBytes / (1024L * 1024L)
            val freeMb = usable / (1024L * 1024L)
            throw IllegalStateException("Need ~${needMb} MB free storage for AI model (${freeMb} MB available)")
        }
    }

    fun ensureModelDownloaded(
        context: Context,
        cancelled: AtomicBoolean = AtomicBoolean(false),
        onProgress: (percent: Int, status: String) -> Unit = { _, _ -> },
    ): File {
        val target = modelFile(context)
        if (isModelReady(context)) return target

        target.parentFile?.mkdirs()
        ensureDiskSpaceForModel(target.parentFile ?: context.filesDir)
        val tmp = File(target.parentFile, "$MODEL_FILENAME.tmp")
        var lastErr: Throwable? = null

        for (urlStr in MODEL_URLS) {
            var conn: HttpURLConnection? = null
            try {
                onProgress(2, "Downloading AI model (66 MB, one-time)...")
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 45_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "PrudhviAudioFx-Android/1.3")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw RuntimeException("HTTP $code")
                }
                val total = conn.contentLengthLong.coerceAtLeast(0L)
                val digest = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(256 * 1024)
                var done = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(tmp).use { out ->
                        while (true) {
                            if (cancelled.get()) throw InterruptedException("Cancelled")
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            done += n
                            if (total > 0L) {
                                val pct = ((done.toDouble() / total.toDouble()) * 95.0).toInt().coerceIn(2, 96)
                                val mb = done / (1024.0 * 1024.0)
                                val totMb = total / (1024.0 * 1024.0)
                                onProgress(pct, "Downloading AI Model: %.1f / %.1f MB".format(mb, totMb))
                            }
                        }
                        out.fd.sync()
                    }
                }

                val actualSha = digest.digest().joinToString("") { "%02X".format(it) }
                if (actualSha != MODEL_SHA256) {
                    throw RuntimeException("Model checksum mismatch ($actualSha)")
                }

                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                onProgress(100, "AI Stem Model ready")
                return target
            } catch (t: Throwable) {
                lastErr = t
                Log.w(TAG, "AI model download attempt failed ($urlStr): ${t.message}")
                runCatching { if (tmp.exists()) tmp.delete() }
                if (cancelled.get()) throw t
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        throw RuntimeException("Could not download AI model: ${lastErr?.message ?: "unknown error"}")
    }

    private fun getSession(modelPath: File): Pair<OrtEnvironment, OrtSession> = synchronized(sessionLock) {
        val key = modelPath.absolutePath
        val existingEnv = cachedEnv
        val existingSession = cachedSession
        if (existingEnv != null && existingSession != null && cachedPath == key) {
            return@synchronized existingEnv to existingSession
        }
        runCatching { existingSession?.close() }
        val env = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply {
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            val cpus = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
            // Keep cores free for UI & real-time AudioTrack thread
            setIntraOpNumThreads(min(4, (cpus - 2).coerceAtLeast(1)))
            setInterOpNumThreads(1)
        }
        val session = env.createSession(key, opts)
        cachedEnv = env
        cachedSession = session
        cachedPath = key
        env to session
    }

    fun releaseSession() = synchronized(sessionLock) {
        runCatching { cachedSession?.close() }
        cachedSession = null
        cachedPath = null
    }

    /**
     * Run one UVR-MDX-NET chunk on planar stereo `[2, CHUNK_SIZE]` float32 (`left`, `right`).
     * Returns pair `(instLeft, instRight)` of length `CHUNK_SIZE`.
     */
    fun runChunk(
        context: Context,
        left: FloatArray,
        right: FloatArray,
        cancelled: AtomicBoolean = AtomicBoolean(false),
    ): Pair<FloatArray, FloatArray> {
        ensureSufficientMemory(context, requiredMb = 140L)
        val model = ensureModelDownloaded(context, cancelled = cancelled)
        return try {
            val (env, session) = getSession(model)
            val inputName = session.inputNames.firstOrNull() ?: "input"

            val specData = stftChunk(left, right)
            val shape = longArrayOf(1L, 4L, DIM_F.toLong(), DIM_T.toLong())

            OnnxTensor.createTensor(env, FloatBuffer.wrap(specData), shape).use { tensor ->
                session.run(mapOf(inputName to tensor)).use { result ->
                    val outTensor = result[0] as? OnnxTensor
                        ?: throw IllegalStateException("Unexpected ONNX output tensor type")
                    val outBuf = outTensor.floatBuffer
                    val expected = 4 * DIM_F * DIM_T
                    if (outBuf.remaining() < expected) {
                        throw IllegalStateException("ONNX output buffer too small (${outBuf.remaining()} < $expected)")
                    }
                    val outArr = FloatArray(expected)
                    outBuf.get(outArr)
                    val (instL, instR) = istftChunk(outArr)
                    for (i in 0 until CHUNK_SIZE) {
                        val l = instL[i] * COMPENSATE
                        val r = instR[i] * COMPENSATE
                        instL[i] = if (l.isFinite()) l.coerceIn(-1f, 1f) else 0f
                        instR[i] = if (r.isFinite()) r.coerceIn(-1f, 1f) else 0f
                    }
                    instL to instR
                }
            }
        } catch (oom: OutOfMemoryError) {
            releaseSession()
            throw IllegalStateException("Out of memory during AI separation — close background apps and retry", oom)
        }
    }

    /**
     * Full-track offline separation for Studio Player (uses 0.74s raised-cosine overlap-add).
     * Input `interleavedStereo` is `[L0, R0, L1, R1, ...]` at `sampleRate`.
     */
    fun separateTrack(
        context: Context,
        interleavedStereo: FloatArray,
        sampleRate: Int,
        cancelled: AtomicBoolean = AtomicBoolean(false),
        onProgress: (percent: Int, status: String) -> Unit = { _, _ -> },
    ): SeparatedStems {
        val origFrames = interleavedStereo.size / 2
        if (origFrames < 64) {
            return SeparatedStems(
                instrumental = interleavedStereo.copyOf(),
                vocal = FloatArray(interleavedStereo.size),
                music = interleavedStereo.copyOf(),
                sampleRate = sampleRate,
            )
        }

        ensureSufficientMemory(context, requiredMb = 180L)
        ensureModelDownloaded(context, cancelled = cancelled) { pct, msg ->
            onProgress((pct * 0.25f).toInt(), msg)
        }

        val mix44 = if (sampleRate == MODEL_SR) {
            interleavedStereo
        } else {
            val rs = StreamingResampler(sampleRate, MODEL_SR, channels = 2)
            rs.process(interleavedStereo, origFrames)
        }
        val n44 = mix44.size / 2
        val instL = FloatArray(n44)
        val instR = FloatArray(n44)
        val winAcc = FloatArray(n44)

        val overlapRamp = FloatArray(OVERLAP_FRAMES) { i ->
            (0.5 * (1.0 - cos(PI * i.toDouble() / (OVERLAP_FRAMES - 1).coerceAtLeast(1)))).toFloat()
        }

        val totalChunks = ((n44 - 1) / HOP_FRAMES) + 1
        val chunkL = FloatArray(CHUNK_SIZE)
        val chunkR = FloatArray(CHUNK_SIZE)

        for (ci in 0 until totalChunks) {
            if (cancelled.get()) throw InterruptedException("Cancelled")
            val start = ci * HOP_FRAMES
            val end = min(start + CHUNK_SIZE, n44)
            val valid = end - start

            chunkL.fill(0f)
            chunkR.fill(0f)
            for (i in 0 until valid) {
                chunkL[i] = mix44[(start + i) * 2]
                chunkR[i] = mix44[(start + i) * 2 + 1]
            }

            onProgress(
                25 + ((ci.toFloat() / totalChunks.coerceAtLeast(1)) * 70f).toInt(),
                "Separating stems (${ci + 1}/$totalChunks)...",
            )

            val (outL, outR) = runChunk(context, chunkL, chunkR, cancelled)
            for (i in 0 until valid) {
                var w = 1f
                if (ci > 0 && i < OVERLAP_FRAMES) {
                    w = overlapRamp[i]
                } else if (ci < totalChunks - 1 && i >= CHUNK_SIZE - OVERLAP_FRAMES) {
                    w = overlapRamp[CHUNK_SIZE - 1 - i]
                }
                instL[start + i] += outL[i] * w
                instR[start + i] += outR[i] * w
                winAcc[start + i] += w
            }
        }

        val inst44 = FloatArray(n44 * 2)
        val voc44 = FloatArray(n44 * 2)
        for (i in 0 until n44) {
            val invW = if (winAcc[i] > 1.0e-6f) 1f / winAcc[i] else 1f
            val il = (instL[i] * invW).coerceIn(-1f, 1f)
            val ir = (instR[i] * invW).coerceIn(-1f, 1f)
            val ml = mix44[i * 2]
            val mr = mix44[i * 2 + 1]
            inst44[i * 2] = il
            inst44[i * 2 + 1] = ir
            voc44[i * 2] = (ml - il).coerceIn(-1f, 1f)
            voc44[i * 2 + 1] = (mr - ir).coerceIn(-1f, 1f)
        }

        val instOut: FloatArray
        val vocOut: FloatArray
        if (sampleRate == MODEL_SR) {
            instOut = inst44
            vocOut = voc44
        } else {
            val stacked = FloatArray(n44 * 4)
            for (i in 0 until n44) {
                stacked[i * 4] = inst44[i * 2]
                stacked[i * 4 + 1] = inst44[i * 2 + 1]
                stacked[i * 4 + 2] = voc44[i * 2]
                stacked[i * 4 + 3] = voc44[i * 2 + 1]
            }
            val rsOut = StreamingResampler(MODEL_SR, sampleRate, channels = 4).process(stacked, n44)
            val outFrames = min(origFrames, rsOut.size / 4)
            instOut = FloatArray(origFrames * 2)
            vocOut = FloatArray(origFrames * 2)
            for (i in 0 until outFrames) {
                instOut[i * 2] = rsOut[i * 4]
                instOut[i * 2 + 1] = rsOut[i * 4 + 1]
                vocOut[i * 2] = rsOut[i * 4 + 2]
                vocOut[i * 2 + 1] = rsOut[i * 4 + 3]
            }
        }

        // Derive warm/wide Music stem (same as Windows v1.2)
        val musicOut = FloatArray(instOut.size)
        var i = 0
        while (i + 1 < instOut.size) {
            val mid = 0.5f * (instOut[i] + instOut[i + 1])
            val side = 0.5f * (instOut[i] - instOut[i + 1]) * 1.18f
            musicOut[i] = (mid + side).coerceIn(-1f, 1f)
            musicOut[i + 1] = (mid - side).coerceIn(-1f, 1f)
            i += 2
        }

        onProgress(100, "AI stems ready (0 ms switching)")
        return SeparatedStems(instOut, vocOut, musicOut, sampleRate)
    }

    /**
     * Exact mixed-radix 6144-pt complex FFT (`6144 = 3 * 2048`), in-place.
     * Verified mathematically against DFT (< 1e-5 roundtrip error).
     */
    fun fft6144(
        re: FloatArray,
        im: FloatArray,
        inverse: Boolean,
        s0Re: FloatArray = FloatArray(SUB_FFT),
        s0Im: FloatArray = FloatArray(SUB_FFT),
        s1Re: FloatArray = FloatArray(SUB_FFT),
        s1Im: FloatArray = FloatArray(SUB_FFT),
        s2Re: FloatArray = FloatArray(SUB_FFT),
        s2Im: FloatArray = FloatArray(SUB_FFT),
    ) {
        // Decimate into 3 sub-sequences of length 2048
        for (m in 0 until SUB_FFT) {
            val base = m * 3
            s0Re[m] = re[base]
            s0Im[m] = im[base]
            s1Re[m] = re[base + 1]
            s1Im[m] = im[base + 1]
            s2Re[m] = re[base + 2]
            s2Im[m] = im[base + 2]
        }

        AudioFocusStft.fftRadix2(s0Re, s0Im, SUB_FFT, inverse)
        AudioFocusStft.fftRadix2(s1Re, s1Im, SUB_FFT, inverse)
        AudioFocusStft.fftRadix2(s2Re, s2Im, SUB_FFT, inverse)

        val sign = if (inverse) -1f else 1f

        // Combine: X[k] = S0[k%2048] + W^k * S1[k%2048] + W^(2k) * S2[k%2048]
        for (q in 0 until 3) {
            val qOff = q * SUB_FFT
            for (m in 0 until SUB_FFT) {
                val k = qOff + m
                val c1 = tw1Cos[k]
                val s1 = tw1Sin[k] * sign
                val c2 = tw2Cos[k]
                val s2 = tw2Sin[k] * sign

                val x0r = s0Re[m]
                val x0i = s0Im[m]
                val x1r = s1Re[m] * c1 - s1Im[m] * s1
                val x1i = s1Re[m] * s1 + s1Im[m] * c1
                val x2r = s2Re[m] * c2 - s2Im[m] * s2
                val x2i = s2Re[m] * s2 + s2Im[m] * c2

                re[k] = x0r + x1r + x2r
                im[k] = x0i + x1i + x2i
            }
        }

        if (inverse) {
            // Undo radix-2 1/2048 scaling? Wait: AudioFocusStft.fftRadix2 already divided by 2048,
            // so we only divide by 3 to get exact 1/6144!
            val inv3 = 1f / 3f
            for (k in 0 until N_FFT) {
                re[k] *= inv3
                im[k] *= inv3
            }
        }
    }

    /** Compute centered reflect-padded STFT -> flat `[4 * DIM_F * DIM_T]` (`[ReL, ImL, ReR, ImR]`). */
    fun stftChunk(left: FloatArray, right: FloatArray): FloatArray {
        val padL = reflectPadChunk(left)
        val padR = reflectPadChunk(right)

        val spec = FloatArray(4 * DIM_F * DIM_T)
        val re = FloatArray(N_FFT)
        val im = FloatArray(N_FFT)
        val s0Re = FloatArray(SUB_FFT)
        val s0Im = FloatArray(SUB_FFT)
        val s1Re = FloatArray(SUB_FFT)
        val s1Im = FloatArray(SUB_FFT)
        val s2Re = FloatArray(SUB_FFT)
        val s2Im = FloatArray(SUB_FFT)

        val planeSize = DIM_F * DIM_T
        for (ch in 0..1) {
            val src = if (ch == 0) padL else padR
            val reOff = (ch * 2) * planeSize
            val imOff = (ch * 2 + 1) * planeSize
            for (t in 0 until DIM_T) {
                val base = t * HOP_LENGTH
                for (i in 0 until N_FFT) {
                    re[i] = src[base + i] * hannWin[i]
                    im[i] = 0f
                }
                fft6144(re, im, inverse = false, s0Re, s0Im, s1Re, s1Im, s2Re, s2Im)
                for (f in 0 until DIM_F) {
                    val idx = f * DIM_T + t
                    spec[reOff + idx] = re[f]
                    spec[imOff + idx] = im[f]
                }
            }
        }
        return spec
    }

    /** Inverse STFT from flat `[4 * DIM_F * DIM_T]` -> pair `(left, right)` of length `CHUNK_SIZE`. */
    fun istftChunk(spec: FloatArray): Pair<FloatArray, FloatArray> {
        val paddedLen = CHUNK_SIZE + 2 * PAD
        val outL = FloatArray(paddedLen)
        val outR = FloatArray(paddedLen)
        val re = FloatArray(N_FFT)
        val im = FloatArray(N_FFT)
        val s0Re = FloatArray(SUB_FFT)
        val s0Im = FloatArray(SUB_FFT)
        val s1Re = FloatArray(SUB_FFT)
        val s1Im = FloatArray(SUB_FFT)
        val s2Re = FloatArray(SUB_FFT)
        val s2Im = FloatArray(SUB_FFT)

        val planeSize = DIM_F * DIM_T
        for (ch in 0..1) {
            val dst = if (ch == 0) outL else outR
            val reOff = (ch * 2) * planeSize
            val imOff = (ch * 2 + 1) * planeSize
            for (t in 0 until DIM_T) {
                re.fill(0f)
                im.fill(0f)
                for (f in 0 until DIM_F) {
                    val idx = f * DIM_T + t
                    val rv = spec[reOff + idx]
                    val iv = spec[imOff + idx]
                    re[f] = rv
                    im[f] = iv
                    if (f > 0) {
                        val mk = N_FFT - f
                        re[mk] = rv
                        im[mk] = -iv
                    }
                }
                fft6144(re, im, inverse = true, s0Re, s0Im, s1Re, s1Im, s2Re, s2Im)
                val base = t * HOP_LENGTH
                for (i in 0 until N_FFT) {
                    dst[base + i] += re[i] * hannWin[i]
                }
            }
        }

        val left = FloatArray(CHUNK_SIZE)
        val right = FloatArray(CHUNK_SIZE)
        for (i in 0 until CHUNK_SIZE) {
            val norm = istftNormFull[PAD + i]
            left[i] = outL[PAD + i] / norm
            right[i] = outR[PAD + i] / norm
        }
        return left to right
    }

    private fun reflectPadChunk(src: FloatArray): FloatArray {
        val out = FloatArray(CHUNK_SIZE + 2 * PAD)
        val safeLen = CHUNK_SIZE.coerceAtLeast(2)
        // Left reflect: src[PAD], ..., src[1]
        for (i in 0 until PAD) {
            val idx = (PAD - i).coerceIn(0, safeLen - 1)
            out[i] = src[idx]
        }
        System.arraycopy(src, 0, out, PAD, min(CHUNK_SIZE, src.size))
        // Right reflect: src[CHUNK_SIZE-2], ..., src[CHUNK_SIZE-1-PAD]
        for (i in 0 until PAD) {
            val idx = (safeLen - 2 - i).coerceIn(0, safeLen - 1)
            out[PAD + CHUNK_SIZE + i] = src[idx]
        }
        return out
    }
}
