package com.muse.kantorai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Navy = Color(0xFF0F1B2D)
val NavyLight = Color(0xFF1E3A5F)
val Amber = Color(0xFFF2A541)
val Teal = Color(0xFF2A9D8F)
val Paper = Color(0xFFF6F7F9)

// Skema CERAH bermerek (v1.1.4) — dipakai SELALU, apa pun tema sistem
// perangkat, supaya teks gelap selalu terbaca di atas latar krem
// (sebelumnya skema gelap; pemilik minta background cerah).
private val BrandLightColors = lightColorScheme(
    primary = GoldDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF7E8C8),
    onPrimaryContainer = Color(0xFF3A2E0E),
    secondary = BrandTeal,
    onSecondary = Color.White,
    tertiary = GoldDeep,
    background = GradientTop,
    onBackground = OnDark,
    surface = CardSurface,
    onSurface = OnDark,
    surfaceVariant = CardSurfaceAlt,
    onSurfaceVariant = OnDarkMuted,
    outline = Color(0xFFC9B892),
    error = DangerSoft,
    errorContainer = LockedSurface,
    onErrorContainer = OnDark
)

@Composable
fun KantorAiTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BrandLightColors,
        typography = Typography,
        content = content
    )
}
