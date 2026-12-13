package com.example.grounding.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grounding.core.designsystem.theme.GroundingTheme
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.feature.grounding.GroundingRoute
import com.example.grounding.feature.home.HomeRoute
import com.example.grounding.feature.support.SupportRoute
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

private enum class Phase1Destination {
    HOME,
    SUPPORT,
}

/**
 * UI only. Sessions live in the coordinator and playback service, so activity
 * recreation never interrupts a session (architecture spec §4).
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var coordinator: InterventionCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GroundingTheme {
                val interventionState by coordinator.state.collectAsStateWithLifecycle()
                var destination by rememberSaveable { mutableStateOf(Phase1Destination.HOME) }
                val screenModifier = Modifier.fillMaxSize().safeDrawingPadding()

                val showSessionScreen =
                    interventionState is InterventionState.Active ||
                        interventionState is InterventionState.OutcomeCheck

                if (showSessionScreen) {
                    GroundingRoute(modifier = screenModifier)
                } else {
                    BackHandler(enabled = destination == Phase1Destination.SUPPORT) {
                        destination = Phase1Destination.HOME
                    }
                    when (destination) {
                        Phase1Destination.HOME ->
                            HomeRoute(
                                modifier = screenModifier,
                                onOpenSupport = { destination = Phase1Destination.SUPPORT },
                            )

                        Phase1Destination.SUPPORT ->
                            SupportRoute(
                                modifier = screenModifier,
                                onBack = { destination = Phase1Destination.HOME },
                            )
                    }
                }
            }
        }
    }
}
