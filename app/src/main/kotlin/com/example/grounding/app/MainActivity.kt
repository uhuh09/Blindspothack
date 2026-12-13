package com.example.grounding.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.example.grounding.core.designsystem.theme.GroundingTheme
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.feature.home.Fold
import com.example.grounding.feature.home.HomeRoute
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var coordinator: InterventionCoordinator
    private var tileRequest by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleTile(intent)
        val features =
            WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this).map {
                it.displayFeatures.filterIsInstance<FoldingFeature>()
            }
        setContent {
            val folds by features.collectAsStateWithLifecycle(emptyList())
            var origin by remember { mutableStateOf(IntOffset.Zero) }
            GroundingTheme(darkTheme = true) {
                // Measure the child itself so window-relative hinge coordinates include system insets exactly once.
                Box(Modifier.fillMaxSize().background(Color(0xff112443)).safeDrawingPadding()) {
                    HomeRoute(
                        modifier =
                            Modifier.fillMaxSize().onGloballyPositioned {
                                val bounds = it.boundsInWindow()
                                origin = IntOffset(bounds.left.toInt(), bounds.top.toInt())
                            },
                        folds =
                            folds.map {
                                val b = it.bounds
                                if (it.orientation == FoldingFeature.Orientation.VERTICAL) {
                                    Fold(b.left - origin.x, b.right - origin.x, true)
                                } else {
                                    Fold(b.top - origin.y, b.bottom - origin.y, false)
                                }
                            },
                        tile = tileRequest,
                        consumeTile = { tileRequest = 0 },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTile(intent)
    }

    private fun handleTile(intent: Intent) {
        if (intent.component?.className == "com.example.grounding.app.TileStart") tileRequest++
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) coordinator.dispatch(InterventionEvent.StopVisual)
    }
}
