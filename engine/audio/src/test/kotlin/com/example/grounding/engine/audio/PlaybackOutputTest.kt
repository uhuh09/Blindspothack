package com.example.grounding.engine.audio

import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.safety.AudioConnectionTracker
import com.example.grounding.engine.safety.AudioRoute
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackOutputTest {
    private val tracker = AudioConnectionTracker()
    private val headset = tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
    private val plain = CovePlan()
    private val guided = plain.copy(voiceConnection = headset.revision)

    @Test
    fun newBaselineAtPrepareTimeCannotAuthorizeDifferentHeadphonesOrSpeaker() {
        val replacement = tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(2))
        val speaker = tracker.update(AudioRoute.BUILT_IN_SPEAKER, setOf(3))
        for (plan in listOf(plain, guided)) {
            assertTrue(headset.permitsPlayback(plan, headset, false))
            assertFalse(headset.permitsPlayback(plan, replacement, false))
            assertFalse(headset.permitsPlayback(plan, speaker, false))
        }
        assertTrue(speaker.permitsPlayback(plain, speaker, false))
        assertFalse(speaker.permitsPlayback(guided, speaker, false))
    }

    @Test
    fun reconnectDuringPreparationCannotReuseTheOldApprovalOrVoice() {
        tracker.removed(listOf(1))
        val reconnected = tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        assertFalse(headset.permitsPlayback(plain, reconnected, false))
        assertFalse(reconnected.permitsPlayback(guided, reconnected, false))
        assertTrue(reconnected.permitsPlayback(plain, reconnected, false))
    }

    @Test
    fun matchingOutputCannotOverrideAnActiveCallSilenceOrAnUnknownRoute() {
        assertFalse(headset.permitsPlayback(plain, headset, true))
        for (mode in listOf(SoundMode.SILENT, SoundMode.TAPS)) {
            assertFalse(headset.permitsPlayback(plain.copy(mode = mode), headset, false))
        }
        val unknown = tracker.update(AudioRoute.SHARED_OR_UNKNOWN)
        assertFalse(unknown.permitsPlayback(plain, unknown, false))
    }
}
