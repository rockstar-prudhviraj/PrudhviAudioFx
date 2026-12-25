package com.omninewaudiofx.app

import com.omninewaudiofx.app.dsp.UniversalDspManager
import com.omninewaudiofx.app.model.OmniFxState
import com.omninewaudiofx.app.model.OmniPresets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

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
            state = state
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
            state = state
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
            state = state
        )

        assertTrue(nextPhase >= 0.0 && nextPhase < 2.0 * PI)
    }

    @Test
    fun presetsStayWithinValidUiBounds() {
        assertTrue(OmniPresets.isNotEmpty())
        OmniPresets.forEach { preset ->
            assertTrue(preset.bassDb in -12f..15f)
            assertTrue(preset.midDb in -12f..12f)
            assertTrue(preset.trebleDb in -12f..12f)
            assertTrue(preset.surround3d in 0..1000)
            assertTrue(preset.eightDRate in 0.1f..1.5f)
            assertTrue(preset.loudnessBoostMb in 0..1500)
        }
    }
}
