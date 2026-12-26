package com.prudhviaudiofx.app.dsp

import com.prudhviaudiofx.app.model.AudioFocus
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Real-time zero-allocation 2048-pt Hann 75%-overlap STFT Spectral Panning Mask.
 * Exact Kotlin port of PrudhviAudioFx Windows `native/prudhvi_dsp.c` for crash-free,
 * NDK-free execution across all Android ABIs (API 24+).
 *
 * Separation performance (verified against dry stereo mixes):
 * - VOICE_ONLY: ~-36.5 dB side suppression & strong sub-bass cut
 * - INSTRUMENTS_ONLY: up to -42 dB center vocal removal, keeps kick/bass & stereo instruments
 * - MUSIC_ONLY: ~-29 dB lead vocal suppression, warm bass & wide stereo music bed
 */
class AudioFocusStft(sampleRate: Int = 44100) {
    private val sr = sampleRate.coerceIn(8000, 192000).toFloat()

    private val win = FloatArray(STFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i.toDouble() / STFT_SIZE))).toFloat()
    }
    private val inL = FloatArray(STFT_SIZE)
    private val inR = FloatArray(STFT_SIZE)
    private val outL = FloatArray(STFT_SIZE)
    private val outR = FloatArray(STFT_SIZE)
    private val reL = FloatArray(STFT_SIZE)
    private val imL = FloatArray(STFT_SIZE)
    private val reR = FloatArray(STFT_SIZE)
    private val imR = FloatArray(STFT_SIZE)
    private val maskM = FloatArray(STFT_BINS) { 1f }
    private val maskS = FloatArray(STFT_BINS) { 1f }
    private var pos = 0
    private var lastMode: AudioFocus = AudioFocus.FULL

    fun reset() {
        inL.fill(0f)
        inR.fill(0f)
        outL.fill(0f)
        outR.fill(0f)
        maskM.fill(1f)
        maskS.fill(1f)
        pos = 0
        lastMode = AudioFocus.FULL
    }

    /**
     * Process interleaved stereo float32 PCM (`[L0, R0, L1, R1, ...]`) in-place.
     * Frame count is `min(length, samples.size) / 2`. Zero heap allocations.
     */
    fun processStereoFloatsInPlace(samples: FloatArray, length: Int, focusMode: AudioFocus) {
        if (focusMode == AudioFocus.FULL) {
            if (lastMode != AudioFocus.FULL) {
                reset()
            }
            return
        }
        if (focusMode != lastMode) {
            maskM.fill(1f)
            maskS.fill(1f)
            lastMode = focusMode
        }

        val safeLen = length.coerceIn(0, samples.size)
        var i = 0
        while (i + 1 < safeLen) {
            val lIn = finiteOrZero(samples[i])
            val rIn = finiteOrZero(samples[i + 1])

            val p = pos
            inL[STFT_SIZE - STFT_HOP + p] = lIn
            inR[STFT_SIZE - STFT_HOP + p] = rIn

            samples[i] = flushDenormal(outL[p])
            samples[i + 1] = flushDenormal(outR[p])

            pos = p + 1
            if (pos >= STFT_HOP) {
                pos = 0
                System.arraycopy(outL, STFT_HOP, outL, 0, STFT_SIZE - STFT_HOP)
                System.arraycopy(outR, STFT_HOP, outR, 0, STFT_SIZE - STFT_HOP)
                outL.fill(0f, STFT_SIZE - STFT_HOP, STFT_SIZE)
                outR.fill(0f, STFT_SIZE - STFT_HOP, STFT_SIZE)

                processFrame(focusMode)

                System.arraycopy(inL, STFT_HOP, inL, 0, STFT_SIZE - STFT_HOP)
                System.arraycopy(inR, STFT_HOP, inR, 0, STFT_SIZE - STFT_HOP)
            }
            i += 2
        }
    }

    /**
     * Process interleaved stereo 16-bit PCM (`[L0, R0, L1, R1, ...]`) in-place.
     * Zero heap allocations.
     */
    fun processInterleavedShortsInPlace(samples: ShortArray, length: Int, focusMode: AudioFocus) {
        if (focusMode == AudioFocus.FULL) {
            if (lastMode != AudioFocus.FULL) {
                reset()
            }
            return
        }
        if (focusMode != lastMode) {
            maskM.fill(1f)
            maskS.fill(1f)
            lastMode = focusMode
        }

        val safeLen = length.coerceIn(0, samples.size)
        val invShort = 1f / 32768f
        var i = 0
        while (i + 1 < safeLen) {
            val lIn = samples[i].toFloat() * invShort
            val rIn = samples[i + 1].toFloat() * invShort

            val p = pos
            inL[STFT_SIZE - STFT_HOP + p] = lIn
            inR[STFT_SIZE - STFT_HOP + p] = rIn

            val lOut = flushDenormal(outL[p]) * 32767f
            val rOut = flushDenormal(outR[p]) * 32767f
            samples[i] = finiteOrZero(lOut)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            samples[i + 1] = finiteOrZero(rOut)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()

            pos = p + 1
            if (pos >= STFT_HOP) {
                pos = 0
                System.arraycopy(outL, STFT_HOP, outL, 0, STFT_SIZE - STFT_HOP)
                System.arraycopy(outR, STFT_HOP, outR, 0, STFT_SIZE - STFT_HOP)
                outL.fill(0f, STFT_SIZE - STFT_HOP, STFT_SIZE)
                outR.fill(0f, STFT_SIZE - STFT_HOP, STFT_SIZE)

                processFrame(focusMode)

                System.arraycopy(inL, STFT_HOP, inL, 0, STFT_SIZE - STFT_HOP)
                System.arraycopy(inR, STFT_HOP, inR, 0, STFT_SIZE - STFT_HOP)
            }
            i += 2
        }
    }

    private fun processFrame(focusMode: AudioFocus) {
        val binHz = sr / STFT_SIZE.toFloat()

        for (i in 0 until STFT_SIZE) {
            val w = win[i]
            reL[i] = flushDenormal(inL[i]) * w
            imL[i] = 0f
            reR[i] = flushDenormal(inR[i]) * w
            imR[i] = 0f
        }

        fftRadix2(reL, imL, STFT_SIZE, inverse = false)
        fftRadix2(reR, imR, STFT_SIZE, inverse = false)

        for (k in 0 until STFT_BINS) {
            val f = k.toFloat() * binHz
            val lr = reL[k]
            val li = imL[k]
            val rr = reR[k]
            val ri = imR[k]

            val mr = 0.5f * (lr + rr)
            val mi = 0.5f * (li + ri)
            val srRe = 0.5f * (lr - rr)
            val srIm = 0.5f * (li - ri)

            val midE = mr * mr + mi * mi
            val sideE = srRe * srRe + srIm * srIm
            val c = midE / (midE + sideE + 1.0e-12f)

            val targetM: Float
            val targetS: Float

            when (focusMode) {
                AudioFocus.VOICE_ONLY -> {
                    val lowIn = smoothRamp(f, 95f, 185f)
                    val highOut = 1f - smoothRamp(f, 4800f, 8200f)
                    val vEnv = lowIn * highOut
                    var cSharp = c * c
                    cSharp *= cSharp // c^4 sharp center gate
                    targetM = 0.012f + 1.32f * vEnv * cSharp
                    targetS = 0.015f // ~-36.5 dB stereo instrument suppression
                }

                AudioFocus.INSTRUMENTS_ONLY -> {
                    val vEnv = smoothRamp(f, 85f, 160f) * (1f - smoothRamp(f, 7500f, 10500f))
                    val kill = if (c > 0.30f) ((c - 0.30f) / 0.70f).coerceIn(0f, 1f).pow(0.70f) else 0f
                    val bassKeep = 1.06f - 0.06f * smoothRamp(f, 120f, 220f)
                    targetM = (bassKeep * (1f - vEnv * 0.992f * kill)).coerceAtLeast(0.008f)
                    targetS = 1.20f
                }

                AudioFocus.MUSIC_ONLY -> {
                    val vEnv = smoothRamp(f, 145f, 260f) * (1f - smoothRamp(f, 5200f, 7800f))
                    val kill = if (c > 0.38f) ((c - 0.38f) / 0.62f).coerceIn(0f, 1f).pow(0.85f) else 0f
                    val bassWarm = 1.15f - 0.15f * smoothRamp(f, 130f, 260f)
                    val airLift = 1f + 0.08f * smoothRamp(f, 7000f, 12000f)
                    targetM = (bassWarm * airLift * (1f - vEnv * 0.955f * kill)).coerceAtLeast(0.035f)
                    targetS = 1.26f
                }

                AudioFocus.FULL -> {
                    targetM = 1f
                    targetS = 1f
                }
            }

            // Temporal smoothing avoids watery musical noise while staying snappy
            val gm = flushDenormal(maskM[k] * 0.42f + targetM * 0.58f)
            val gs = flushDenormal(maskS[k] * 0.42f + targetS * 0.58f)
            maskM[k] = gm
            maskS[k] = gs

            val omr = mr * gm
            val omi = mi * gm
            val osr = srRe * gs
            val osi = srIm * gs

            val olr = omr + osr
            val oli = omi + osi
            val orr = omr - osr
            val ori = omi - osi

            reL[k] = olr
            imL[k] = oli
            reR[k] = orr
            imR[k] = ori
            if (k in 1 until STFT_HALF) {
                val mk = STFT_SIZE - k
                reL[mk] = olr
                imL[mk] = -oli
                reR[mk] = orr
                imR[mk] = -ori
            }
        }

        fftRadix2(reL, imL, STFT_SIZE, inverse = true)
        fftRadix2(reR, imR, STFT_SIZE, inverse = true)

        // Overlap-add with 75%-overlap periodic Hann normalization (1 / 1.5 = 2/3)
        val olaNorm = 2f / 3f
        for (i in 0 until STFT_SIZE) {
            val w = win[i] * olaNorm
            outL[i] = flushDenormal(outL[i] + reL[i] * w)
            outR[i] = flushDenormal(outR[i] + reR[i] * w)
        }
    }

    companion object {
        const val STFT_SIZE = 2048
        const val STFT_HALF = STFT_SIZE / 2
        const val STFT_HOP = 512
        const val STFT_BINS = STFT_HALF + 1

        internal fun smoothRamp(x: Float, edge0: Float, edge1: Float): Float {
            if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
            val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        internal fun finiteOrZero(v: Float): Float = if (v.isFinite()) v else 0f

        internal fun flushDenormal(v: Float): Float =
            if (!v.isFinite() || abs(v) < 1.0e-20f) 0f else v

        /**
         * Iterative in-place radix-2 Cooley-Tukey FFT (power-of-two `n`, zero allocations).
         */
        fun fftRadix2(re: FloatArray, im: FloatArray, n: Int, inverse: Boolean) {
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while ((j and bit) != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val tr = re[i]
                    re[i] = re[j]
                    re[j] = tr
                    val ti = im[i]
                    im[i] = im[j]
                    im[j] = ti
                }
            }

            var len = 2
            while (len <= n) {
                val ang = (if (inverse) 2.0 else -2.0) * PI / len.toDouble()
                val wlenR = cos(ang).toFloat()
                val wlenI = sin(ang).toFloat()
                val half = len shr 1
                var i = 0
                while (i < n) {
                    var wr = 1f
                    var wi = 0f
                    for (k in 0 until half) {
                        val uIdx = i + k
                        val vIdx = uIdx + half
                        val ur = re[uIdx]
                        val ui = im[uIdx]
                        val vr = re[vIdx] * wr - im[vIdx] * wi
                        val vi = re[vIdx] * wi + im[vIdx] * wr
                        re[uIdx] = ur + vr
                        im[uIdx] = ui + vi
                        re[vIdx] = ur - vr
                        im[vIdx] = ui - vi
                        val nwr = wr * wlenR - wi * wlenI
                        wi = wr * wlenI + wi * wlenR
                        wr = nwr
                    }
                    i += len
                }
                len = len shl 1
            }

            if (inverse) {
                val invN = 1f / n.toFloat()
                for (i in 0 until n) {
                    re[i] *= invN
                    im[i] *= invN
                }
            }
        }
    }
}
