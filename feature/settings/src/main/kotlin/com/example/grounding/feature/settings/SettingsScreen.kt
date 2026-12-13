package com.example.grounding.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** Profiles, automation level, data deletion and consent withdrawal. */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    // Placeholder. Follow the Route/Screen/ViewModel pattern in :feature:home.
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.feature_settings_title))
    }
}
