package com.example.grounding.core.model

/** Session profiles (architecture spec §8). Durations live with the protocol definition, not here. */
enum class GroundingProfile {
    QUICK,
    STANDARD,
    GENTLE,
    VOICE_FREE,
    EXTERNAL_FOCUS,
    SILENT,
    AMBIENT,
}

/** Phases of the standard protocol (architecture spec §8). */
enum class GroundingPhase {
    ARRIVAL,
    SPATIAL_ORIENTATION,
    SENSORY_GROUNDING,
    REORIENTATION,
}

/** How a session started. Recorded with every session. */
enum class InitiationSource {
    APP,
    QUICK_SETTINGS_TILE,
    NOTIFICATION,
    WATCH,
    AUTOMATIC_OFFER,
}
