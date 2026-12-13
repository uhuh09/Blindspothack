package com.example.grounding.feature.guardian

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** Opt-in monitoring setup with plain-language signal permissions. Roadmap phase 3+. */
@Composable
fun GuardianScreen(modifier: Modifier = Modifier) {
    // Placeholder. Follow the Route/Screen/ViewModel pattern in :feature:home.
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.feature_guardian_title))
    }
}
