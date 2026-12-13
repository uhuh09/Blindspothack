package com.example.grounding.engine.intervention

import com.example.grounding.core.model.CovePlan

interface GroundingPlayer {
    /** Actual playhead, including buffering and audio focus interruptions. */
    val positionMs: Long
    val playing: Boolean

    fun start(
        plan: CovePlan,
        fromMs: Long,
        interrupted: () -> Unit,
    )

    fun say(prompt: Int)

    fun stop()
}

interface HapticPlayer {
    fun tap()

    fun stop()
}
