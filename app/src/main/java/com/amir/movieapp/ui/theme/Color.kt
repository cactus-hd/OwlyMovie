package com.amir.movieapp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Theme-aware Owly color tokens.
 * The light palette keeps the original grey/white identity; the dark palette
 * is supplied by MovieappTheme and these tokens follow it automatically.
 */
val OwlyBackground: Color
    @Composable get() = MaterialTheme.colorScheme.background

val OwlySurface: Color
    @Composable get() = MaterialTheme.colorScheme.surface

val OwlySurfaceSoft: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceVariant

val OwlyInk: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface

val OwlyMuted: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

val OwlyLine: Color
    @Composable get() = MaterialTheme.colorScheme.outline

val OwlyAccent: Color
    @Composable get() = MaterialTheme.colorScheme.primary

val OwlyAccentSoft: Color
    @Composable get() = MaterialTheme.colorScheme.primaryContainer

val OwlyRating = Color(0xFFF2B544)
val OwlyDark = Color(0xFF15171A)
