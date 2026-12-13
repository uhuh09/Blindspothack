package com.example.grounding.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors =
    lightColorScheme(
        primary = Moss,
        secondary = Clay,
        background = Mist,
        surface = Stone,
        onBackground = Ink,
        onSurface = Ink,
    )

private val DarkColors =
    darkColorScheme(
        primary = NightMoss,
        secondary = Clay,
        background = NightStone,
        surface = Ink,
        onBackground = Stone,
        onSurface = Stone,
    )

/**
 * App theme. Dynamic color is intentionally off: the palette must stay predictable
 * and low-stimulation regardless of wallpaper.
 */
@Composable
fun GroundingTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
