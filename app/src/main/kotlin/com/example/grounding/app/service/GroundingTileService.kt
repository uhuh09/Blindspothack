package com.example.grounding.app.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.grounding.app.MainActivity
import com.example.grounding.app.R
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One-action manual start from Quick Settings (architecture spec §2, §15). */
@AndroidEntryPoint
class GroundingTileService : TileService() {
    @Inject
    lateinit var coordinator: InterventionCoordinator

    @Inject
    lateinit var preferencesCache: PreferencesRuntimeCache

    private var listeningScope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        listeningScope?.cancel()
        listeningScope =
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
                scope.launch {
                    coordinator.state.collect { state ->
                        updateTile(state)
                    }
                }
            }
    }

    override fun onStopListening() {
        listeningScope?.cancel()
        listeningScope = null
        super.onStopListening()
    }

    override fun onClick() {
        if (coordinator.state.value is InterventionState.Active) {
            coordinator.dispatch(InterventionEvent.Stop)
            return
        }

        coordinator.dispatch(
            InterventionEvent.ManualStart(
                profile = preferencesCache.currentPreferences.defaultProfile,
                source = InitiationSource.QUICK_SETTINGS_TILE,
            ),
        )

        // If SafetyGate blocked audio (e.g. no private headphones), open the app so the user
        // immediately sees why and can tap Silent grounding.
        if (coordinator.state.value !is InterventionState.Active) {
            openApp()
        }
    }

    private fun updateTile(state: InterventionState) {
        val tile = qsTile ?: return
        val active = state is InterventionState.Active
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.subtitle =
            getString(
                if (active) R.string.tile_subtitle_active else R.string.tile_subtitle_idle,
            )
        tile.updateTile()
    }

    private fun openApp() {
        val intent =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent =
                PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
