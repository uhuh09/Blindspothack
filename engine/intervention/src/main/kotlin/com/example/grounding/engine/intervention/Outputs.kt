package com.example.grounding.engine.intervention

import com.example.grounding.core.model.CovePlan
import com.example.grounding.engine.safety.AudioConnection

interface GroundingPlayer {
    /** Actual playhead, including buffering and audio focus interruptions. */
    val positionMs: Long
    val playing: Boolean

    /** Recheck the approved connection before preparing audio and immediately before playback. */
    fun start(
        plan: CovePlan,
        fromMs: Long,
        expectedOutput: AudioConnection,
        interrupted: () -> Unit,
    )

    fun say(prompt: Int)

    fun stop()
}

interface HapticPlayer {
    fun tap()

    fun stop()
}
