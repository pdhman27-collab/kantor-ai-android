package com.muse.kantorai.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Palet merek Kantor Muse — selaras logo (biru gelap → tosca).
 * Semua layar memakai palet ini supaya tampilannya konsisten,
 * apa pun tema sistem perangkat.
 */

// Gradasi latar: biru gelap → biru laut → tosca.
val GradientTop = Color(0xFF081A30)
val GradientMid = Color(0xFF0E3A4E)
val GradientBottom = Color(0xFF0E6B60)

// Teks di atas latar gelap.
val OnDark = Color(0xFFF2F6FA)
val OnDarkMuted = Color(0xFFB9C9DA)

// Permukaan kartu: navy pekat dengan garis tepi putih sangat tipis.
val CardSurface = Color(0xFF122941)
val CardSurfaceAlt = Color(0xFF1B3A56)
val CardBorder = Color(0x1FFFFFFF)

// Aksen merek.
val BrandAmber = Color(0xFFF2A541)
val BrandAmberText = Color(0xFF241A05) // teks gelap di atas tombol amber
val BrandTeal = Color(0xFF2EC4B6)
val BrandTealDark = Color(0xFF0F766E) // gelembung chat pemilik
val SuccessGreen = Color(0xFF3ECF8E)
val DangerSoft = Color(0xFFFF7A7A)
val LockedSurface = Color(0xFF5A2323)

/**
 * Latar bersama untuk SEMUA layar: gradasi vertikal biru gelap → tosca
 * plus lingkaran dekoratif transparan yang halus.
 */
@Composable
fun KantorBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(GradientTop, GradientMid, GradientBottom)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Lingkaran tosca besar di kanan atas.
            drawCircle(
                color = BrandTeal,
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.92f, size.height * 0.06f),
                alpha = 0.16f
            )
            // Lingkaran amber di kiri bawah.
            drawCircle(
                color = BrandAmber,
                radius = size.minDimension * 0.30f,
                center = Offset(size.width * 0.02f, size.height * 0.98f),
                alpha = 0.12f
            )
            // Lingkaran putih samar di kiri tengah.
            drawCircle(
                color = Color.White,
                radius = size.minDimension * 0.18f,
                center = Offset(size.width * 0.10f, size.height * 0.30f),
                alpha = 0.05f
            )
        }
        content()
    }
}

/** Kartu standar: sudut 20dp, permukaan navy, garis tepi tipis, elevasi halus. */
@Composable
fun KantorCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        content = content
    )
}

/** Tombol utama: amber merek dengan teks gelap, tinggi 52dp, sudut 16dp. */
@Composable
fun KantorPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = BrandAmber,
            contentColor = BrandAmberText,
            disabledContainerColor = Color(0xFF3A4A5E),
            disabledContentColor = Color(0xFF8FA3B8)
        ),
        content = content
    )
}

/** Tombol sekunder: garis tepi amber, teks amber, latar transparan. */
@Composable
fun KantorSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BrandAmber),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = BrandAmber,
            disabledContentColor = Color(0xFF8FA3B8)
        ),
        content = content
    )
}
