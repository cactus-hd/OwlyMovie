package com.amir.movieapp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val OwlyColorScheme = lightColorScheme(
    primary = OwlyAccent,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = OwlyAccentSoft,
    onPrimaryContainer = OwlyInk,
    secondary = OwlyInk,
    onSecondary = androidx.compose.ui.graphics.Color.White,
    background = OwlyBackground,
    onBackground = OwlyInk,
    surface = OwlySurface,
    onSurface = OwlyInk,
    surfaceVariant = OwlySurfaceSoft,
    onSurfaceVariant = OwlyMuted,
    outline = OwlyLine
)

@Composable
fun MovieappTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    // Dynamic system colors are intentionally disabled to keep Owly visually consistent.
    MaterialTheme(
        colorScheme = OwlyColorScheme,
        typography = Typography,
        content = content
    )
}
