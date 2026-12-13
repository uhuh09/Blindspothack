package com.example.grounding.engine.intervention

import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GroundingProtocolTest {
    @Test
    fun `standard profile follows four-phase boundaries from architecture spec section 8`() {
        assertEquals(300_000L, GroundingProtocol.durationMs(GroundingProfile.STANDARD))
        assertEquals(GroundingPhase.ARRIVAL, GroundingProtocol.phaseAt(GroundingProfile.STANDARD, 0L))
        assertEquals(GroundingPhase.ARRIVAL, GroundingProtocol.phaseAt(GroundingProfile.STANDARD, 44_999L))
        assertEquals(GroundingPhase.SPATIAL_ORIENTATION, GroundingProtocol.phaseAt(GroundingProfile.STANDARD, 45_000L))
        assertEquals(GroundingPhase.SENSORY_GROUNDING, GroundingProtocol.phaseAt(GroundingProfile.STANDARD, 120_000L))
        assertEquals(GroundingPhase.REORIENTATION, GroundingProtocol.phaseAt(GroundingProfile.STANDARD, 240_000L))
    }

    @Test
    fun `ambient profile has no fixed duration and stays in Arrival`() {
        assertNull(GroundingProtocol.durationMs(GroundingProfile.AMBIENT))
        assertEquals(GroundingPhase.ARRIVAL, GroundingProtocol.phaseAt(GroundingProfile.AMBIENT, 600_000L))
    }

    @Test
    fun `silent profile uses 90s provisional duration and steady haptic pulse`() {
        assertEquals(90_000L, GroundingProtocol.durationMs(GroundingProfile.SILENT))
        assertEquals(HapticPattern.STEADY_PULSE, GroundingProtocol.hapticPatternFor(GroundingProfile.SILENT))
        assertEquals(HapticPattern.SLOW_PULSE, GroundingProtocol.hapticPatternFor(GroundingProfile.GENTLE))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects negative elapsed time`() {
        GroundingProtocol.phaseAt(GroundingProfile.STANDARD, -1L)
    }
}
