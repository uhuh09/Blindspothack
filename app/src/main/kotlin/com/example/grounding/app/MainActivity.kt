package com.example.grounding.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grounding.core.designsystem.theme.GroundingTheme
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.feature.grounding.GroundingRoute
import com.example.grounding.feature.home.HomeRoute
import com.example.grounding.feature.insights.InsightsRoute
import com.example.grounding.feature.settings.AudioGainPreviewScreen
import com.example.grounding.feature.settings.SettingsRoute
import com.example.grounding.feature.support.SupportRoute
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Primary top-level tabs (architecture spec §13, ADR 0007). */
private enum class TopLevelTab(val labelRes: Int) {
    ANCHOR(R.string.nav_anchor),
    INSIGHTS(R.string.nav_insights),
    SETTINGS(R.string.nav_settings),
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
                var currentTab by rememberSaveable { mutableStateOf(TopLevelTab.ANCHOR) }
                var showSupport by rememberSaveable { mutableStateOf(false) }

                val showSessionScreen =
                    interventionState is InterventionState.Active ||
                        interventionState is InterventionState.OutcomeCheck

                val active = interventionState as? InterventionState.Active
                if (active?.previewGain != null) {
                    BackHandler { stopAudioGainPreview() }
                    AudioGainPreviewScreen(
                        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                        onStop = ::stopAudioGainPreview,
                    )
                } else if (showSessionScreen) {
                    // Active session and outcome check always override navigation (ADR 0007).
                    GroundingRoute(modifier = Modifier.fillMaxSize().safeDrawingPadding())
                } else if (showSupport) {
                    BackHandler { showSupport = false }
                    SupportRoute(
                        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                        onBack = { showSupport = false },
                    )
                } else {
                    BackHandler(enabled = currentTab != TopLevelTab.ANCHOR) {
                        currentTab = TopLevelTab.ANCHOR
                    }
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            GroundingNavigationBar(
                                currentTab = currentTab,
                                onSelectTab = { currentTab = it },
                            )
                        },
                    ) { innerPadding ->
                        val tabModifier = Modifier.fillMaxSize().padding(innerPadding)
                        when (currentTab) {
                            TopLevelTab.ANCHOR ->
                                HomeRoute(
                                    modifier = tabModifier,
                                    onOpenSupport = { showSupport = true },
                                )

                            TopLevelTab.INSIGHTS ->
                                InsightsRoute(modifier = tabModifier)

                            TopLevelTab.SETTINGS ->
                                SettingsRoute(modifier = tabModifier)
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        stopAudioGainPreview()
        super.onStop()
    }

    private fun stopAudioGainPreview() {
        val active = coordinator.state.value as? InterventionState.Active ?: return
        if (active.previewGain != null) {
            coordinator.dispatch(InterventionEvent.AudioGainPreviewFinished(active.sessionId, audible = false))
        }
    }
}

@Composable
private fun GroundingNavigationBar(
    currentTab: TopLevelTab,
    onSelectTab: (TopLevelTab) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        TopLevelTab.entries.forEach { tab ->
            val selected = tab == currentTab
            val iconColor =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = { TabIcon(tab = tab, tint = iconColor) },
                label = { Text(stringResource(tab.labelRes)) },
            )
        }
    }
}

@Composable
private fun TabIcon(
    tab: TopLevelTab,
    tint: Color,
) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = Stroke(width = 2.dp.toPx())
        when (tab) {
            TopLevelTab.ANCHOR -> {
                drawCircle(color = tint, radius = size.minDimension * 0.42f, style = stroke)
                drawCircle(color = tint, radius = size.minDimension * 0.16f)
            }

            TopLevelTab.INSIGHTS -> {
                val barWidth = size.width * 0.2f
                val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.1f, size.height * 0.55f),
                    size = Size(barWidth, size.height * 0.35f),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.4f, size.height * 0.30f),
                    size = Size(barWidth, size.height * 0.60f),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.7f, size.height * 0.15f),
                    size = Size(barWidth, size.height * 0.75f),
                    cornerRadius = corner,
                )
            }

            TopLevelTab.SETTINGS -> {
                val lineY = listOf(0.25f, 0.50f, 0.75f)
                val knobX = listOf(0.35f, 0.68f, 0.45f)
                lineY.forEachIndexed { index, yRatio ->
                    val y = size.height * yRatio
                    drawLine(
                        color = tint,
                        start = Offset(size.width * 0.1f, y),
                        end = Offset(size.width * 0.9f, y),
                        strokeWidth = 2.dp.toPx(),
                    )
                    drawCircle(
                        color = tint,
                        radius = 3.dp.toPx(),
                        center = Offset(size.width * knobX[index], y),
                    )
                }
            }
        }
    }
}
