package com.example.grounding.app.service

import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState.Active
import com.example.grounding.engine.safety.AudioRouteSource

/** Only the system-protected tile can request a fresh start. Media buttons belong to one playback attempt. */
internal class PlaybackControls(
    private val coordinator: InterventionCoordinator,
    private val routes: AudioRouteSource,
) {
    private var playingId: String? = null

    fun owns(active: Active): Boolean = active.plan.audible && playingId == active.sessionId

    /** A destroyed service must not leave its player running or interrupt a newer attempt. */
    fun detach() {
        val current = (coordinator.state.value as? Active)?.takeIf(::owns)
        playingId = null
        if (current != null && !current.paused) coordinator.dispatch(InterventionEvent.Interrupted)
    }

    /** A new service cannot claim the old media buttons for an already-paused session. */
    fun attach(active: Active): Boolean {
        if (!active.plan.audible || active.message != null) return false
        if (playingId == active.sessionId) return true
        if (active.paused) return false
        playingId = active.sessionId
        return true
    }

    fun tile(
        requestedId: String?,
        saved: () -> CovePlan,
    ) {
        if (requestedId != null) {
            command(requestedId, InterventionEvent.Resume)
        } else if (coordinator.state.value !is Active) {
            val plan = saved().copy(voiceConnection = null)
            if (!plan.audible) return
            coordinator.dispatch(
                InterventionEvent.ManualStart(GroundingProfile.VOICE_FREE, InitiationSource.QUICK_SETTINGS_TILE, plan),
            )
        }
    }

    fun command(
        id: String,
        event: InterventionEvent,
    ) {
        val active = coordinator.state.value as? Active ?: return
        if (id != active.sessionId || !owns(active)) return
        when (event) {
            InterventionEvent.Stop -> coordinator.dispatch(event)
            InterventionEvent.Pause -> if (!active.paused) coordinator.dispatch(event)
            InterventionEvent.Resume -> {
                if (!active.paused || active.message != null) return
                // Also guard nonverbal playback against headphones being removed during a pause.
                val current = routes.currentConnection()
                // The query can synchronously publish a route loss or interruption.
                if (coordinator.state.value !== active) return
                if (current != active.audioConnection) {
                    coordinator.dispatch(InterventionEvent.RouteLost)
                } else {
                    coordinator.dispatch(InterventionEvent.ResumeFromShortcut(id))
                }
            }
            else -> return
        }
    }
}
