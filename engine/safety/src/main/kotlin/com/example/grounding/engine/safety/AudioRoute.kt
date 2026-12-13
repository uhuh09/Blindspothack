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

/** Implemented by :engine:audio on top of AudioManager. */
interface AudioRouteSource {
    val route: StateFlow<AudioRoute>
}
