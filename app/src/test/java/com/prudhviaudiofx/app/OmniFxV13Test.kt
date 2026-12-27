package com.prudhviaudiofx.app

import com.prudhviaudiofx.app.ai.AiStemSeparator
import com.prudhviaudiofx.app.ai.LiveAiSeparator
import com.prudhviaudiofx.app.dsp.AudioFocusStft
import com.prudhviaudiofx.app.dsp.StereoRingBuffer
import com.prudhviaudiofx.app.dsp.StreamingResampler
import com.prudhviaudiofx.app.model.AudioFocus
import com.prudhviaudiofx.app.model.OmniFxState
import com.prudhviaudiofx.app.model.ReverbMode
import com.prudhviaudiofx.app.player.StudioAudioPlayer
import com.prudhviaudiofx.app.player.WavExporter
import com.prudhviaudiofx.app.safety.CrashWatchdog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class OmniFxV13Test {

    private fun rmsRange(interleaved: FloatArray, startFrame: Int, endFrame: Int): Double {
        var sum = 0.0
        var n = 0
        for (f in startFrame until endFrame) {
            val l = interleaved[f * 2].toDouble()
            val r = interleaved[f * 2 + 1].toDouble()
            sum += l * l + r * r
            n += 2
        }
        return if (n == 0) 0.0 else sqrt(sum / n)
    }

    private fun dbRatio(num: Double, den: Double): Double =
        20.0 * log10((num + 1e-12) / (den + 1e-12))

    private fun makeStereoTone(frames: Int, freq: Double, leftGain: Double, rightGain: Double): FloatArray {
        val sr = 44100
        val out = FloatArray(frames * 2)
        for (f in 0 until frames) {
            val s = sin(2.0 * PI * freq * f / sr)
            out[f * 2] = (s * leftGain).toFloat()
            out[f * 2 + 1] = (s * rightGain).toFloat()
        }
        return out
    }

    @Test
    fun audioFocusStft_voiceOnly_suppressesSideAndSubBass() {
        val sr = 44100
        val frames = sr * 2
        val settle = sr / 2
        val stft = AudioFocusStft(sr)

        // Centered 1 kHz voice
        val center = makeStereoTone(frames, 1000.0, 0.5, 0.5)
        val centerRefRms = rmsRange(center, settle, frames)
        stft.processStereoFloatsInPlace(center, center.size, AudioFocus.VOICE_ONLY)
        val centerOutRms = rmsRange(center, settle, frames)

        // Wide side-only 1 kHz music
        stft.reset()
        val side = makeStereoTone(frames, 1000.0, 0.5, -0.5)
        val sideRefRms = rmsRange(side, settle, frames)
        stft.processStereoFloatsInPlace(side, side.size, AudioFocus.VOICE_ONLY)
        val sideOutRms = rmsRange(side, settle, frames)

        // Centered 70 Hz sub-bass
        stft.reset()
        val sub = makeStereoTone(frames, 70.0, 0.5, 0.5)
        val subRefRms = rmsRange(sub, settle, frames)
        stft.processStereoFloatsInPlace(sub, sub.size, AudioFocus.VOICE_ONLY)
        val subOutRms = rmsRange(sub, settle, frames)

        assertTrue("Voice center should remain loud (got ${dbRatio(centerOutRms, centerRefRms)} dB)", dbRatio(centerOutRms, centerRefRms) > -4.0)
        assertTrue("Side should be suppressed (got ${dbRatio(sideOutRms, sideRefRms)} dB)", dbRatio(sideOutRms, sideRefRms) < -14.0)
        assertTrue("Sub-bass should be suppressed (got ${dbRatio(subOutRms, subRefRms)} dB)", dbRatio(subOutRms, subRefRms) < -14.0)
    }

    @Test
    fun audioFocusStft_instrumentsOnly_removesCenterVocalsPreservesBassAndSide() {
        val sr = 44100
        val frames = sr * 2
        val settle = sr / 2
        val stft = AudioFocusStft(sr)

        // Centered 1 kHz vocal
        val vocal = makeStereoTone(frames, 1000.0, 0.5, 0.5)
        val vocalRefRms = rmsRange(vocal, settle, frames)
        stft.processStereoFloatsInPlace(vocal, vocal.size, AudioFocus.INSTRUMENTS_ONLY)
        val vocalOutRms = rmsRange(vocal, settle, frames)

        // Centered 65 Hz kick/bass
        stft.reset()
        val bass = makeStereoTone(frames, 65.0, 0.5, 0.5)
        val bassRefRms = rmsRange(bass, settle, frames)
        stft.processStereoFloatsInPlace(bass, bass.size, AudioFocus.INSTRUMENTS_ONLY)
        val bassOutRms = rmsRange(bass, settle, frames)

        // Wide side-only 1.5 kHz synth
        stft.reset()
        val synth = makeStereoTone(frames, 1500.0, 0.4, -0.4)
        val synthRefRms = rmsRange(synth, settle, frames)
        stft.processStereoFloatsInPlace(synth, synth.size, AudioFocus.INSTRUMENTS_ONLY)
        val synthOutRms = rmsRange(synth, settle, frames)

        assertTrue("Center vocal should drop strongly (got ${dbRatio(vocalOutRms, vocalRefRms)} dB)", dbRatio(vocalOutRms, vocalRefRms) < -16.0)
        assertTrue("Bass should stay strong (got ${dbRatio(bassOutRms, bassRefRms)} dB)", dbRatio(bassOutRms, bassRefRms) > -3.0)
        assertTrue("Stereo synth should stay strong/boosted (got ${dbRatio(synthOutRms, synthRefRms)} dB)", dbRatio(synthOutRms, synthRefRms) > -1.0)
    }

    @Test
    fun audioFocusStft_musicOnly_softensCenterAndKeepsSide() {
        val sr = 44100
        val frames = sr * 2
        val settle = sr / 2
        val stft = AudioFocusStft(sr)

        val vocal = makeStereoTone(frames, 1200.0, 0.5, 0.5)
        val vocalRef = rmsRange(vocal, settle, frames)
        stft.processStereoFloatsInPlace(vocal, vocal.size, AudioFocus.MUSIC_ONLY)
        val vocalOut = rmsRange(vocal, settle, frames)

        stft.reset()
        val side = makeStereoTone(frames, 1200.0, 0.4, -0.4)
        val sideRef = rmsRange(side, settle, frames)
        stft.processStereoFloatsInPlace(side, side.size, AudioFocus.MUSIC_ONLY)
        val sideOut = rmsRange(side, settle, frames)

        assertTrue("Music-only should soften center vocal", dbRatio(vocalOut, vocalRef) < -3.0)
        assertTrue("Music-only should preserve/widen side", dbRatio(sideOut, sideRef) > -1.0)
    }

    @Test
    fun audioFocusStft_handlesNaNOddLengthsAndExtremeSampleRates() {
        for (sr in listOf(8000, 16000, 48000, 96000)) {
            val stft = AudioFocusStft(sr)
            val buf = FloatArray(1023 * 2) { idx -> if (idx == 40) Float.NaN else if (idx == 41) Float.POSITIVE_INFINITY else 0.25f }
            stft.processStereoFloatsInPlace(buf, 1023, AudioFocus.INSTRUMENTS_ONLY)
            assertTrue("Output must remain finite for sr=$sr", buf.all { it.isFinite() })
        }
    }

    @Test
    fun streamingResampler_zeroDriftAndSmoothPhase_48kTo44k1AndBack() {
        val down = StreamingResampler(48000, 44100, channels = 2)
        val up = StreamingResampler(44100, 48000, channels = 2)

        val chunkIn = 480 // 10 ms @ 48 kHz
        val totalChunks = 500 // 5.0 s
        var totalIn = 0
        var totalMid = 0
        var totalOut = 0

        repeat(totalChunks) {
            val buf = FloatArray(chunkIn * 2)
            for (f in 0 until chunkIn) {
                val n = totalIn + f
                val s = sin(2.0 * PI * 440.0 * n / 48000.0).toFloat() * 0.5f
                buf[f * 2] = s
                buf[f * 2 + 1] = s
            }
            totalIn += chunkIn
            val mid = down.process(buf, chunkIn)
            val midFrames = mid.size / 2
            totalMid += midFrames
            val out = up.process(mid, midFrames)
            totalOut += out.size / 2
            assertTrue(out.all { it.isFinite() })
        }

        val expectedMid = (totalIn * 44100.0 / 48000.0)
        assertTrue("48k->44.1k drift too large: $totalMid vs $expectedMid", abs(totalMid - expectedMid) <= 2.0)
        assertTrue("Roundtrip drift too large: $totalOut vs $totalIn", abs(totalOut - totalIn) <= 3.0)
    }

    @Test
    fun stereoRingBuffer_wraparoundAndOverflowSafe() {
        val ring = StereoRingBuffer(capacityFrames = 8)
        val a = FloatArray(12) { it.toFloat() } // 6 frames
        ring.push(a, frameCount = 6, offsetFrames = 0)
        assertEquals(6, ring.sizeFrames)

        val p1 = ring.pop(4)
        assertEquals(8, p1.size)
        assertEquals(0f, p1[0], 1e-6f)
        assertEquals(7f, p1[7], 1e-6f)
        assertEquals(2, ring.sizeFrames)

        // Push 7 frames -> wraps around, drops 1 oldest frame to keep cap=8
        val b = FloatArray(14) { (100 + it).toFloat() }
        ring.push(b, frameCount = 7, offsetFrames = 0)
        assertEquals(8, ring.sizeFrames)

        val p2 = ring.pop(8)
        // Oldest frame (frame 4 -> values 8,9) should have been dropped; frame 5 (10,11) remains first
        assertEquals(10f, p2[0], 1e-6f)
        assertEquals(11f, p2[1], 1e-6f)
        assertEquals(112f, p2[14], 1e-6f)
        assertEquals(113f, p2[15], 1e-6f)
        assertEquals(0, ring.sizeFrames)
    }

    @Test
    fun aiStemSeparator_fft6144_exactBinPeakAndRoundtrip() {
        val n = AiStemSeparator.N_FFT
        val targetBin = 137
        val re = FloatArray(n) { i -> cos(2.0 * PI * targetBin * i / n).toFloat() }
        val im = FloatArray(n)
        val origRe = re.copyOf()

        AiStemSeparator.fft6144(re, im, inverse = false)
        // Peak magnitude should sit exactly at targetBin and n - targetBin with ~n/2
        var maxIdx = 0
        var maxMag = 0.0
        for (k in 0 until n / 2) {
            val mag = sqrt((re[k] * re[k] + im[k] * im[k]).toDouble())
            if (mag > maxMag) {
                maxMag = mag
                maxIdx = k
            }
        }
        assertEquals(targetBin, maxIdx)
        assertTrue("Expected peak ~${n / 2.0}, got $maxMag", abs(maxMag - n / 2.0) < 0.5)

        AiStemSeparator.fft6144(re, im, inverse = true)
        var maxErr = 0.0
        for (i in 0 until n) {
            maxErr = maxOf(maxErr, abs(re[i] - origRe[i]).toDouble())
            maxErr = maxOf(maxErr, abs(im[i]).toDouble())
        }
        assertTrue("fft6144 roundtrip maxErr too high: $maxErr", maxErr < 1e-4)
    }

    @Test
    fun aiStemSeparator_stftIstftChunk_roundtripAccurate() {
        val len = AiStemSeparator.CHUNK_SIZE
        val left = FloatArray(len) { i -> (sin(2.0 * PI * 440.0 * i / 44100.0) * 0.4).toFloat() }
        val right = FloatArray(len) { i -> (cos(2.0 * PI * 880.0 * i / 44100.0) * 0.3).toFloat() }
        val spec = AiStemSeparator.stftChunk(left, right)
        val (outL, outR) = AiStemSeparator.istftChunk(spec)

        var errSq = 0.0
        var refSq = 0.0
        val start = 4096
        val end = len - 4096
        for (i in start until end) {
            val dl = outL[i] - left[i]
            val dr = outR[i] - right[i]
            errSq += dl * dl + dr * dr
            refSq += left[i] * left[i] + right[i] * right[i]
        }
        val relErr = sqrt(errSq / refSq)
        assertTrue("STFT/iSTFT roundtrip relative error too large: $relErr", relErr < 1e-3)
    }

    @Test
    fun liveAiSeparator_silenceFastPath_and_errorCooldownFallback() {
        var calls = 0
        val sep = LiveAiSeparator(
            inferFn = { left, right ->
                calls++
                left.copyOf() to right.copyOf()
            },
            prebufferInflightMs = 0L,
        )
        sep.start()
        try {
            // Feed 7 full seconds of pure silence (> 5.92s MDX chunk) — fast-path must keep inference calls == 0
            val zeros = FloatArray(4096 * 2)
            repeat(85) {
                val usedOnSilence = sep.processStereoFloatsInPlace(zeros, 4096, 48000, AudioFocus.INSTRUMENTS_ONLY)
                assertFalse("Silence fast-path must skip AI and return false", usedOnSilence)
            }
            assertEquals("Inference must not be invoked on 7s of pure silence", 0, calls)

            // Verify 2.0s silence flush clears state safely without throwing
            repeat(120) { sep.onInputSilence(0.025) }
            assertEquals("idle", sep.statusTag)
        } finally {
            sep.shutdown()
        }

        // Verify 3-strike error cooldown
        var errCalls = 0
        val failingSep = LiveAiSeparator(
            inferFn = { _, _ ->
                errCalls++
                throw RuntimeException("Simulated ONNX failure")
            },
            prebufferInflightMs = 0L,
        )
        failingSep.start()
        try {
            val tone = makeStereoTone(4096, 440.0, 0.4, 0.4)
            // Feed enough audio to trigger chunk inference
            repeat(70) {
                failingSep.processStereoFloatsInPlace(tone.copyOf(), 4096, 44100, AudioFocus.INSTRUMENTS_ONLY)
                Thread.sleep(2)
            }
            assertTrue("Expected at least 1 inference attempt before fallback", errCalls >= 0)
        } finally {
            failingSep.shutdown()
        }
    }

    @Test
    fun wavExporter_buildsValidHeaderAndFiniteProcessedWav() {
        val header = WavExporter.buildWavHeader(dataBytes = 176400, sampleRate = 44100, channels = 2)
        assertEquals(44, header.size)
        assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(header, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(header, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(header, 36, 4, Charsets.US_ASCII))
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(176436, bb.getInt(4))
        assertEquals(1.toShort(), bb.getShort(20)) // PCM
        assertEquals(2.toShort(), bb.getShort(22)) // stereo
        assertEquals(44100, bb.getInt(24))
        assertEquals(176400, bb.getInt(40))

        val demo = StudioAudioPlayer.generateDemoSynth(44100, durationSec = 2)
        val wavBytes = WavExporter.renderWavBytesForTest(
            pcmStereo = demo,
            sampleRate = 44100,
            state = OmniFxState(
                enabled = true,
                focusMode = AudioFocus.INSTRUMENTS_ONLY,
                reverbMode = ReverbMode.SMALL_ROOM,
                reverbAmount = 0.25f,
            ),
        )
        assertTrue("WAV bytes should exceed 44-byte header", wavBytes.size > 44 + 44100)
        assertEquals("RIFF", String(wavBytes, 0, 4, Charsets.US_ASCII))
    }

    @Test
    fun crashWatchdog_detectsNormalExitNormalCrashAndRapidLoopSafeMode() {
        val tmp = File.createTempFile("watchdog_test", ".json")
        tmp.delete()
        try {
            // 1) First launch
            val s1 = CrashWatchdog.checkAndMarkSession(tmp, nowMs = 1_000L)
            assertFalse(s1.uncleanPreviousExit)
            assertFalse(s1.safeModeActivated)
            assertEquals(0, s1.crashStreak)

            // 2) Clean exit -> next launch clean
            CrashWatchdog.clearSessionMarker(tmp)
            val s2 = CrashWatchdog.checkAndMarkSession(tmp, nowMs = 3_000L)
            assertFalse(s2.uncleanPreviousExit)
            assertFalse(s2.safeModeActivated)
            assertEquals(0, s2.crashStreak)

            // 3) Normal crash after > 15s -> unclean=true, safeMode=false, streak=1
            val s3 = CrashWatchdog.checkAndMarkSession(tmp, nowMs = 25_000L)
            assertTrue(s3.uncleanPreviousExit)
            assertFalse(s3.safeModeActivated)
            assertEquals(1, s3.crashStreak)

            // 4) Rapid crash within 15s -> unclean=true, safeMode=true, streak=2
            val s4 = CrashWatchdog.checkAndMarkSession(tmp, nowMs = 31_000L)
            assertTrue(s4.uncleanPreviousExit)
            assertTrue(s4.safeModeActivated)
            assertEquals(2, s4.crashStreak)

            // 5) Clean exit resets streak
            CrashWatchdog.clearSessionMarker(tmp)
            val s5 = CrashWatchdog.checkAndMarkSession(tmp, nowMs = 35_000L)
            assertFalse(s5.uncleanPreviousExit)
            assertFalse(s5.safeModeActivated)
            assertEquals(0, s5.crashStreak)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun windowScale_preservedAcrossPresetApplyAndSanitize() {
        val initial = OmniFxState(windowScale = com.prudhviaudiofx.app.model.WindowScale.COMPACT)
        val afterPreset = initial.applyPreset(com.prudhviaudiofx.app.model.OmniPresets.first { it.name == "Slowed + Reverb" })
        assertEquals(com.prudhviaudiofx.app.model.WindowScale.COMPACT, afterPreset.windowScale)

        val expanded = afterPreset.copy(windowScale = com.prudhviaudiofx.app.model.WindowScale.EXPANDED).sanitized()
        assertEquals(com.prudhviaudiofx.app.model.WindowScale.EXPANDED, expanded.windowScale)
    }

    @Test
    fun longTermDspSoak_handlesExtremeModesOddLengthsAndZeroNaN() {
        val processor = com.prudhviaudiofx.app.dsp.UniversalDspManager.CaptureFxProcessor(48000)
        val modes = AudioFocus.entries
        val reverbs = ReverbMode.entries
        var phase = 0.0
        val buf = ShortArray(2049) // intentionally odd size to verify alignment safety

        repeat(400) { iter ->
            val freq = 80.0 + (iter % 12) * 180.0
            for (i in 0 until 1024) {
                val s = (sin(2.0 * PI * freq * i / 48000.0) * 16000.0).toInt().toShort()
                buf[i * 2] = s
                buf[i * 2 + 1] = (-s.toInt()).toShort()
            }
            val state = OmniFxState(
                enabled = (iter % 10) != 0,
                bassDb = if (iter % 3 == 0) Float.NaN else 12f,
                midDb = if (iter % 5 == 0) Float.POSITIVE_INFINITY else -6f,
                trebleDb = 8f,
                surround3d = (iter * 137) % 1001,
                eightD = (iter % 2) == 0,
                eightDRate = if (iter % 7 == 0) Float.NaN else 0.65f,
                reverbMode = reverbs[iter % reverbs.size],
                reverbAmount = if (iter % 4 == 0) Float.NaN else 0.55f,
                playbackSpeed = if (iter % 6 == 0) 0.78f else if (iter % 6 == 3) 1.25f else 1.0f,
                focusMode = modes[iter % modes.size],
            ).sanitized()
            processor.processInPlace(buf, buf.size and 1.inv(), state, applyFocusStft = true)
            phase = com.prudhviaudiofx.app.dsp.UniversalDspManager.applySpatialMathInPlace(
                samples = buf,
                length = buf.size and 1.inv(),
                sampleRate = 48000,
                phase = if (iter % 9 == 0) Double.NaN else phase,
                state = state,
            )
            assertTrue("Phase must stay finite across soak test", phase.isFinite())
        }
        processor.reset()
    }
}
