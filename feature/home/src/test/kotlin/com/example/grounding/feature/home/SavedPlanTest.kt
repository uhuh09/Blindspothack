package com.example.grounding.feature.home

import com.example.grounding.core.model.Anchor
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.SoundMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SavedPlanTest {
    @Test
    fun `first launch keeps the normal session defaults`() {
        assertEquals(CovePlan(), restorePlan(emptyMap<String, Any>()))
    }

    @Test
    fun `valid options survive a restart but voice consent does not`() {
        for (mode in SoundMode.entries) {
            for (gain in listOf(0.01f, 0.24f, 1f)) {
                val saved =
                    mapOf(
                        "length" to 180,
                        "mode" to mode.name,
                        "anchor" to "COLOR",
                        "gain" to gain,
                        "taps" to true,
                        "voice" to true,
                        "voiceConnection" to 3L,
                    )
                assertEquals(CovePlan(180, mode, Anchor.COLOR, taps = true, gain = gain), restorePlan(saved))
            }
        }
    }

    @Test
    fun `late settings edits cannot restore voice after revocation or a headphone change`() {
        val original = CovePlan(voiceConnection = 4L)
        val edited = original.copy(duration = 30)
        assertEquals(edited, edited.keepVoiceIfConfirmed(original, 4L))
        assertFalse(edited.keepVoiceIfConfirmed(original, null).voice)
        assertFalse(edited.keepVoiceIfConfirmed(original, 5L).voice)
        assertFalse(edited.keepVoiceIfConfirmed(CovePlan(), 4L).voice)
        assertFalse(edited.copy(voiceConnection = null).keepVoiceIfConfirmed(original, 4L).voice)
        for (mode in listOf(SoundMode.TAPS, SoundMode.SILENT)) {
            assertFalse(edited.copy(mode = mode).keepVoiceIfConfirmed(original, 4L).voice)
        }
    }

    @Test
    fun `missing unknown and wrongly typed sound modes stay silent on quick start`() {
        val saved = mapOf("length" to 30, "gain" to 0.21f, "taps" to true)
        for (options in listOf(saved, saved + ("mode" to "OLD_MODE"), saved + ("mode" to 1))) {
            val plan = restorePlan(options)
            assertEquals(SoundMode.SILENT, plan.mode)
            assertFalse(plan.vibrates)
            assertEquals(30, plan.duration)
            assertEquals(0.21f, plan.gain, 0f)
        }
    }

    @Test
    fun `an invalid sound level cannot start chimes at an unconfirmed volume`() {
        val saved = mapOf("mode" to "CENTERED")
        assertFalse(restorePlan(saved).audible)
        for (gain in listOf(0f, -1f, 1.01f, Float.NaN, Float.POSITIVE_INFINITY, "0.9", 1)) {
            val plan = restorePlan(saved + ("gain" to gain))
            assertEquals(SoundMode.SILENT, plan.mode)
            assertEquals(CovePlan().gain, plan.gain, 0f)
        }
        assertEquals(SoundMode.TAPS, restorePlan(mapOf("mode" to "TAPS")).mode)
    }

    @Test
    fun `invalid values fall back individually without losing valid choices`() {
        val saved = mapOf("mode" to "SILENT", "anchor" to "OLD_ANCHOR", "gain" to 0.12f, "taps" to "true")
        for (length in listOf(-1, 0, 60, 180L, "90")) {
            assertEquals(CovePlan(mode = SoundMode.SILENT, gain = 0.12f), restorePlan(saved + ("length" to length)))
        }
    }
}
