package com.example.grounding.engine.safety

import kotlinx.coroutines.flow.StateFlow

/**
 * Current audio output as far as the platform can tell (architecture spec §11).
 * Bluetooth alone does not mean private: car audio and speakers are [SHARED_OR_UNKNOWN].
 */
enum class AudioRoute {
    WIRED_HEADPHONES,
    BLUETOOTH_HEADPHONES,
    BUILT_IN_SPEAKER,
    SHARED_OR_UNKNOWN,
    NONE,
}

/**
 * True only when the platform classifies the output as private headphones
 * (docs/safety-and-privacy.md #14). Unknown routes count as not private.
 */
val AudioRoute.isPrivateHeadphones: Boolean
    get() = this == AudioRoute.WIRED_HEADPHONES || this == AudioRoute.BLUETOOTH_HEADPHONES

/** Implemented by :engine:audio on top of AudioManager. */
interface AudioRouteSource {
    val route: StateFlow<AudioRoute>

    fun currentRoute(): AudioRoute = route.value
}
