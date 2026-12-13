package com.example.grounding.feature.support

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** Offline-accessible crisis information (e.g. US 988) and user-selected contacts (architecture spec §11). */
@Composable
fun SupportScreen(modifier: Modifier = Modifier) {
    // Placeholder. Follow the Route/Screen/ViewModel pattern in :feature:home.
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.feature_support_title))
    }
}
