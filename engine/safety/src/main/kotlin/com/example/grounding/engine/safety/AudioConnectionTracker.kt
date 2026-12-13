package com.example.grounding.engine.safety

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Single writer on the main thread. Only the current output IDs are held in memory. */
class AudioConnectionTracker : AudioRouteSource {
    private val current = MutableStateFlow(AudioConnection(AudioRoute.SHARED_OR_UNKNOWN, 0))
    override val connection = current.asStateFlow()
    private var selected = emptySet<Int>()

    fun update(
        route: AudioRoute,
        outputIds: Set<Int> = emptySet(),
    ): AudioConnection {
        val previous = current.value
        if (previous.route == route && selected == outputIds) return previous
        selected = outputIds.toSet()
        current.value = AudioConnection(route, previous.revision + 1)
        return current.value
    }

    fun removed(outputIds: Collection<Int>) {
        // Invalidate before re-querying. Android may briefly report a disconnected device again.
        if (outputIds.any { it in selected }) update(AudioRoute.SHARED_OR_UNKNOWN)
    }
}
