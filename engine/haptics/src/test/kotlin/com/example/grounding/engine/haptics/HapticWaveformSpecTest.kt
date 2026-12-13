package com.example.grounding.engine.haptics

import com.example.grounding.engine.intervention.HapticPattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticWaveformSpecTest {
    @Test
    fun `every haptic pattern produces low-amplitude repeating waveform with rest interval`() {
        for (pattern in HapticPattern.entries) {
            val spec = HapticWaveformSpec.forPattern(pattern)
            assertEquals(2, spec.timingsMs.size)
            assertEquals(2, spec.amplitudes.size)
            assertEquals(0, spec.repeatIndex)
            assertTrue("Pulse amplitude should stay gentle (<= 128)", spec.amplitudes[0] in 1..128)
            assertEquals("Rest interval must have zero amplitude", 0, spec.amplitudes[1])
            assertTrue("Rest interval should exceed pulse duration", spec.timingsMs[1] > spec.timingsMs[0])
        }
    }

    @Test
    fun `slow pulse has longer period and gentler amplitude than steady pulse`() {
        val steady = HapticWaveformSpec.forPattern(HapticPattern.STEADY_PULSE)
        val slow = HapticWaveformSpec.forPattern(HapticPattern.SLOW_PULSE)

        assertTrue(slow.timingsMs.sum() > steady.timingsMs.sum())
        assertTrue(slow.amplitudes[0] < steady.amplitudes[0])
    }
}
