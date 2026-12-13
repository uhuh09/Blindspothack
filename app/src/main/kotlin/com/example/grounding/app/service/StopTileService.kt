package com.example.grounding.app.service

import android.service.quicksettings.TileService
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** The system protects this separate control. It never opens an activity or starts a player. */
@AndroidEntryPoint
class StopTileService : TileService() {
    @Inject lateinit var coordinator: InterventionCoordinator

    override fun onClick() {
        // Even from idle, Stop increments the revision and invalidates a pending locked Play.
        coordinator.dispatch(InterventionEvent.Stop)
    }
}
