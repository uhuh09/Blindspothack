package com.example.grounding.engine.audio

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class FocusLossListenerTest {
    @Test
    fun `transient suppression interrupts even when playWhenReady stays true`() {
        var interruptions = 0
        val listener = FocusLossListener { interruptions++ }
        listener.onPlaybackSuppressionReasonChanged(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS)
        listener.onPlaybackSuppressionReasonChanged(Player.PLAYBACK_SUPPRESSION_REASON_NONE)
        assertEquals(1, interruptions)
    }

    @Test
    fun `permanent focus loss interrupts and ordinary pauses do not`() {
        var interruptions = 0
        val listener = FocusLossListener { interruptions++ }
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        assertEquals(0, interruptions)
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)
        assertEquals(1, interruptions)
    }
}
