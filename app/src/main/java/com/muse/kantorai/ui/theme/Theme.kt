package com.muse.kantorai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Navy = Color(0xFF0F1B2D)
val NavyLight = Color(0xFF1E3A5F)
val Amber = Color(0xFFF2A541)
val Teal = Color(0xFF2A9D8F)
val Paper = Color(0xFFF6F7F9)

// Skema gelap bermerek — dipakai SELALU, apa pun tema sistem perangkat,
// supaya teks terang selalu terbaca di atas latar gelap (judul "Kantor Muse"
// sebelumnya gelap di atas gelap karena mengikuti skema sistem).
private val BrandDarkColors = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF241A05),
    primaryContainer = Color(0xFF14524B),
    onPrimaryContainer = Color(0xFFF2F6FA),
    secondary = BrandTeal,
    onSecondary = Color(0xFF06231F),
    tertiary = Amber,
    background = GradientTop,
    onBackground = OnDark,
    surface = CardSurface,
    onSurface = OnDark,
    surfaceVariant = CardSurfaceAlt,
    onSurfaceVariant = OnDarkMuted,
    outline = Color(0xFF4A6076),
    error = DangerSoft,
    errorContainer = LockedSurface,
    onErrorContainer = OnDark
)

@Composable
fun KantorAiTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BrandDarkColors,
        typography = Typography,
        content = content
    )
}
