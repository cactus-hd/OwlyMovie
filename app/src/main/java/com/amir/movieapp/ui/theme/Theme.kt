package com.amir.movieapp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val OwlyLightColorScheme = lightColorScheme(
    primary = Color(0xFFE91E63),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFCE4EC),
    onPrimaryContainer = Color(0xFF202226),
    secondary = Color(0xFF202226),
    onSecondary = Color.White,
    background = Color(0xFFECECEC),
    onBackground = Color(0xFF202226),
    surface = Color.White,
    onSurface = Color(0xFF202226),
    surfaceVariant = Color(0xFFF7F7F7),
    onSurfaceVariant = Color(0xFF777D87),
    outline = Color(0xFFDEDEDE)
)

private val OwlyDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF5B91),
    onPrimary = Color(0xFF2B0716),
    primaryContainer = Color(0xFF542337),
    onPrimaryContainer = Color(0xFFFFD9E5),
    secondary = Color(0xFFD7D9DE),
    onSecondary = Color(0xFF202226),
    background = Color(0xFF111317),
    onBackground = Color(0xFFF2F3F5),
    surface = Color(0xFF1B1E23),
    onSurface = Color(0xFFF2F3F5),
    surfaceVariant = Color(0xFF272B32),
    onSurfaceVariant = Color(0xFFADB3BE),
    outline = Color(0xFF3A404A)
)

@Composable
fun MovieappTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) OwlyDarkColorScheme else OwlyLightColorScheme,
        typography = Typography,
        content = content
    )
}
