package com.example.grounding.app.service

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.CovePlan
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.intervention.InterventionState.Active
import com.example.grounding.engine.safety.AudioConnection
import com.example.grounding.engine.safety.AudioRouteSource
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** One tap authorizes one immediate start. The tile and player both run on the main thread. */
@Singleton
internal class LockedStart
    @Inject
    constructor(
        private val coordinator: InterventionCoordinator,
        private val routes: AudioRouteSource,
        private val clock: MonotonicClock,
    ) {
        private data class Tap(
            val token: String,
            val atMs: Long,
            val state: InterventionState,
            val revision: Long,
            val connection: AudioConnection,
        )

        private var pending: Tap? = null

        fun issue(): String {
            val token = UUID.randomUUID().toString()
            pending =
                Tap(
                    token,
                    clock.nowMs(),
                    coordinator.state.value,
                    coordinator.playbackRevision,
                    routes.currentConnection(),
                )
            return token
        }

        private fun current(tap: Tap): Boolean =
            pending == null &&
                tap.state !is Active &&
                coordinator.state.value === tap.state &&
                coordinator.playbackRevision == tap.revision &&
                clock.nowMs() - tap.atMs in 0L..2500L

        // Skip the route probe for cancelled taps. A probe can itself publish a change.
        private fun stillCurrent(tap: Tap): Boolean =
            current(tap) && routes.currentConnection() == tap.connection && current(tap)

        fun consume(
            token: String?,
            locked: Boolean,
            saved: () -> CovePlan,
        ): String? {
            val tap = pending ?: return null
            if (tap.token != token) return null
            pending = null
            if (!locked || !stillCurrent(tap)) return null
            // A cold preferences read can outlast the tap or a headphone connection.
            val plan = saved()
            if (!stillCurrent(tap)) return null
            PlaybackControls(coordinator, routes).tile(null) { plan }
            return (coordinator.state.value as? Active)?.takeUnless { it.paused }?.sessionId
        }
    }
