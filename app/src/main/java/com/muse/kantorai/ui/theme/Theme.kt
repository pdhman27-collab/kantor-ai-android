package com.muse.kantorai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Navy = Color(0xFF0F1B2D)
val NavyLight = Color(0xFF1E3A5F)
val Amber = Color(0xFFF2A541)
val Teal = Color(0xFF2A9D8F)
val Paper = Color(0xFFF6F7F9)

private val LightColors = lightColorScheme(
    primary = NavyLight,
    onPrimary = Color.White,
    secondary = Teal,
    tertiary = Amber,
    background = Paper,
    surface = Color.White,
    onBackground = Navy,
    onSurface = Navy
)

private val DarkColors = darkColorScheme(
    primary = Amber,
    onPrimary = Navy,
    secondary = Teal,
    tertiary = Amber,
    background = Navy,
    surface = Color(0xFF16273D),
    onBackground = Color(0xFFE8ECF1),
    onSurface = Color(0xFFE8ECF1)
)

@Composable
fun KantorAiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}
