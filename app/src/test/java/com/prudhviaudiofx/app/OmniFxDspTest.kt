package com.prudhviaudiofx.app

import com.prudhviaudiofx.app.dsp.UniversalDspManager
import com.prudhviaudiofx.app.model.OmniFxState
import com.prudhviaudiofx.app.model.OmniPresets
import com.prudhviaudiofx.app.model.ReverbMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class OmniFxDspTest {

    @Test
    fun computeBandGainDb_usesCenterFrequencyThresholds() {
        val state = OmniFxState(bassDb = 8f, midDb = 2f, trebleDb = -3f)

        assertEquals(8f, UniversalDspManager.computeBandGainDb(0, 5, 60f, state), 0.001f)
        assertEquals(8f, UniversalDspManager.computeBandGainDb(1, 5, 250f, state), 0.001f)
        assertEquals(2f, UniversalDspManager.computeBandGainDb(2, 5, 910f, state), 0.001f)
        assertEquals(2f, UniversalDspManager.computeBandGainDb(3, 5, 4000f, state), 0.001f)
        assertEquals(-3f, UniversalDspManager.computeBandGainDb(4, 5, 14000f, state), 0.001f)
    }

    @Test
    fun computeBandGainDb_fallsBackToBandRatioWhenFreqUnavailable() {
        val state = OmniFxState(bassDb = 6f, midDb = 1f, trebleDb = -2f)

        assertEquals(6f, UniversalDspManager.computeBandGainDb(0, 5, -1f, state), 0.001f)
        assertEquals(1f, UniversalDspManager.computeBandGainDb(2, 5, 0f, state), 0.001f)
        assertEquals(-2f, UniversalDspManager.computeBandGainDb(4, 5, -1f, state), 0.001f)
    }

    @Test
    fun applySpatialMathInPlace_noChangeWhenDisabled() {
        val input = shortArrayOf(1000, -1000, 5000, 2000)
        val expected = input.copyOf()
        val state = OmniFxState(enabled = false, surround3d = 900, eightD = true)

        val nextPhase = UniversalDspManager.applySpatialMathInPlace(
            samples = input,
            length = input.size,
            sampleRate = 44100,
            phase = 0.5,
            state = state,
        )

        assertArrayEquals(expected, input)
        assertEquals(0.5, nextPhase, 0.0001)
    }

    @Test
    fun applySpatialMathInPlace_widensStereoForSurround3d() {
        val input = shortArrayOf(1000, -1000)
        val state = OmniFxState(enabled = true, surround3d = 1000, eightD = false)

        UniversalDspManager.applySpatialMathInPlace(
            samples = input,
            length = input.size,
            sampleRate = 44100,
            phase = 0.0,
            state = state,
        )

        assertEquals(2200, input[0].toInt())
        assertEquals(-2200, input[1].toInt())
    }

    @Test
    fun applySpatialMathInPlace_advancesAndWrapsPhaseFor8d() {
        val input = shortArrayOf(10000, 10000, 10000, 10000)
        val state = OmniFxState(enabled = true, surround3d = 0, eightD = true, eightDRate = 1.0f)

        val nextPhase = UniversalDspManager.applySpatialMathInPlace(
            samples = input,
            length = input.size,
            sampleRate = 4,
            phase = PI * 1.5,
            state = state,
        )

        assertTrue(nextPhase >= 0.0 && nextPhase < 2.0 * PI)
    }

    @Test
    fun presetsStayWithinValidUiBoundsAndIncludeSlowedReverb() {
        assertTrue(OmniPresets.size >= 14)
        OmniPresets.forEach { preset ->
            assertTrue(preset.bassDb in -12f..15f)
            assertTrue(preset.midDb in -12f..12f)
            assertTrue(preset.trebleDb in -12f..12f)
            assertTrue(preset.surround3d in 0..1000)
            assertTrue(preset.eightDRate in 0.1f..1.5f)
            assertTrue(preset.loudnessBoostMb in 0..1500)
            assertTrue(preset.reverbAmount in 0f..1f)
            assertTrue(preset.playbackSpeed in 0.65f..1.35f)
        }

        val slowed = OmniPresets.firstOrNull { it.name == "Slowed + Reverb" }
        assertNotNull(slowed)
        val applied = OmniFxState().applyPreset(slowed!!)
        assertEquals(ReverbMode.LARGE_HALL, applied.reverbMode)
        assertTrue(applied.playbackSpeed < 0.9f)
        assertTrue(applied.needsCaptureForFullEffect)
        assertFalse(OmniFxState().needsCaptureForFullEffect)
    }

    @Test
    fun captureFxProcessor_bypassesWhenFlatOrDisabled() {
        val processor = UniversalDspManager.CaptureFxProcessor(sampleRate = 44100)
        val input = shortArrayOf(1200, -1200, 4000, 3500)
        val expected = input.copyOf()

        processor.processInPlace(input, input.size, OmniFxState(enabled = true))
        assertArrayEquals(expected, input)

        processor.processInPlace(
            input,
            input.size,
            OmniFxState(enabled = false, reverbMode = ReverbMode.LARGE_HALL, reverbAmount = 0.8f, playbackSpeed = 0.8f),
        )
        assertArrayEquals(expected, input)
    }

    @Test
    fun captureFxProcessor_producesReverbTailAndHandlesSlowedPitchSafely() {
        val processor = UniversalDspManager.CaptureFxProcessor(sampleRate = 44100)
        val state = OmniFxState(
            enabled = true,
            reverbMode = ReverbMode.LARGE_HALL,
            reverbAmount = 0.75f,
            playbackSpeed = 0.84f,
        )

        // Feed a burst of sine wave followed by silence to verify reverb tail & stability
        val samples = ShortArray(12000)
        for (frame in 0 until 2000) {
            val v = (sin(2.0 * PI * 440.0 * frame / 44100.0) * 12000.0).toInt().toShort()
            samples[frame * 2] = v
            samples[frame * 2 + 1] = v
        }

        processor.processInPlace(samples, samples.size, state)

        val tailEnergy = (8000 until samples.size).sumOf { abs(samples[it].toInt()) }
        assertTrue("Expected audible reverb tail in silent section", tailEnergy > 0)
    }
}
