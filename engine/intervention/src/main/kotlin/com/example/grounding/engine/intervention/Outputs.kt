package com.example.grounding.engine.intervention

import com.example.grounding.core.model.GroundingProfile

/** Implemented by :engine:audio. Only called after the safety gate allows audio. */
interface GroundingPlayer {
    fun start(
        sessionId: String,
        profile: GroundingProfile,
    )

    /** Must stop immediately; never fades past a user stop. */
    fun stop()
}

/** Implemented by :engine:haptics. Used for the silent profile and when audio is not allowed. */
interface HapticPlayer {
    fun start(pattern: HapticPattern)

    fun stop()
}

enum class HapticPattern {
    STEADY_PULSE,
    SLOW_PULSE,
}
