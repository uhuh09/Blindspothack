package com.example.grounding.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

/** Exercise the real home screen with simulated creases, without device-specific flags in the app. */
@Preview(name = "Two hinges", widthDp = 1200, heightDp = 800)
@Composable
fun TrifoldPreview() {
    BoxWithConstraints(Modifier.fillMaxSize().background(ink).safeDrawingPadding()) {
        val third = constraints.maxWidth / 3
        val hinges = listOf(third, 2 * third).map { Fold(it, it, vertical = true) }
        HomeScreen(HomeUiState(), {}, Modifier.fillMaxSize(), hinges)
    }
}

@Preview(name = "Tabletop", widthDp = 680, heightDp = 780)
@Composable
fun TabletopPreview() {
    BoxWithConstraints(Modifier.fillMaxSize().background(ink).safeDrawingPadding()) {
        val middle = constraints.maxHeight / 2
        HomeScreen(HomeUiState(), {}, Modifier.fillMaxSize(), listOf(Fold(middle, middle, vertical = false)))
    }
}
