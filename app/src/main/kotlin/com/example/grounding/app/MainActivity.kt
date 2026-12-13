package com.example.grounding.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.grounding.core.designsystem.theme.GroundingTheme
import com.example.grounding.feature.home.HomeRoute
import dagger.hilt.android.AndroidEntryPoint

/**
 * UI only. Sessions live in the coordinator and playback service, so activity
 * recreation never interrupts a session (architecture spec §4).
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GroundingTheme {
                // TODO: navigation between Home, Insights and Settings (architecture spec §13).
                HomeRoute()
            }
        }
    }
}
