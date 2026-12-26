package com.noorsalah.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val EmeraldPrimary = Color(0xFF136F48)
val EmeraldLight = Color(0xFF4CC38A)
val WarmGold = Color(0xFFD99B26)
val SoftCoral = Color(0xFFD65A5A)

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F2E4),
    onPrimaryContainer = Color(0xFF062E1C),
    secondary = Color(0xFF4D6357),
    onSecondary = Color.White,
    background = Color(0xFFF7F8F6),
    onBackground = Color(0xFF171D1A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171D1A),
    surfaceVariant = Color(0xFFEBEFEA),
    onSurfaceVariant = Color(0xFF4B5951),
    outline = Color(0xFFD3DDD6)
)

private val DarkColors = darkColorScheme(
    primary = EmeraldLight,
    onPrimary = Color(0xFF032919),
    primaryContainer = Color(0xFF0F4C31),
    onPrimaryContainer = Color(0xFFD7F2E4),
    secondary = Color(0xFFB3CCB9),
    onSecondary = Color(0xFF1E3529),
    background = Color(0xFF0F1512),
    onBackground = Color(0xFFE4ECE7),
    surface = Color(0xFF17201C),
    onSurface = Color(0xFFE4ECE7),
    surfaceVariant = Color(0xFF222E28),
    onSurfaceVariant = Color(0xFFA7B8AE),
    outline = Color(0xFF33423A)
)

@Composable
fun NoorSalahTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
