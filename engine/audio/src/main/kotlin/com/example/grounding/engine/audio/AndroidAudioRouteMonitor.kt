package com.example.grounding.engine.audio

import android.content.Context
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.AudioRouteSource
import kotlinx.coroutines.flow.StateFlow

/**
 * Observes output device changes via AudioManager (architecture spec §11).
 * Classify conservatively: anything not clearly private headphones is SHARED_OR_UNKNOWN.
 */
class AndroidAudioRouteMonitor(
    private val context: Context,
) : AudioRouteSource {
    override val route: StateFlow<AudioRoute>
        get() = TODO("Roadmap phase 1: AudioDeviceCallback-backed route state")
}
