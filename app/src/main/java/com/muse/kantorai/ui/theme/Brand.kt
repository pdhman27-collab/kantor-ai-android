package com.muse.kantorai.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Palet merek Kantor Muse — navy gelap + tosca (selaras logo) dengan
 * aksen EMAS mewah. Emas dipakai hemat: nama penting, garis tepi kartu
 * terpilih, ikon, tombol utama, dan kilau halus di latar.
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

// Emas mewah.
val Gold = Color(0xFFD4AF37)
val GoldLight = Color(0xFFE9C767)
val GoldDeep = Color(0xFF9A7B1E)
val GoldBorder = Color(0x59D4AF37) // emas ~35% — garis tepi kartu terpilih
val GoldTint = Color(0x14D4AF37) // emas ~8% — latar chip/pill
val GoldTextOnDark = GoldLight

// Aksen merek.
val BrandAmber = Color(0xFFF2A541)
val BrandAmberText = Color(0xFF241A05) // teks gelap di atas tombol emas
val BrandTeal = Color(0xFF2EC4B6)
val BrandTealDark = Color(0xFF0F766E) // gelembung chat pemilik
val SuccessGreen = Color(0xFF3ECF8E)
val DangerSoft = Color(0xFFFF7A7A)
val LockedSurface = Color(0xFF5A2323)

/** Gradasi emas horizontal — untuk divider dan kilau. */
val GoldGradient: Brush
    get() = Brush.horizontalGradient(
        listOf(Color.Transparent, Gold, Color.Transparent)
    )

/**
 * Latar bersama untuk SEMUA layar: gradasi vertikal biru gelap → tosca,
 * lingkaran dekoratif transparan, plus kilau emas yang sangat samar
 * di sudut kanan atas.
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
            // Lingkaran emas di kiri bawah.
            drawCircle(
                color = Gold,
                radius = size.minDimension * 0.30f,
                center = Offset(size.width * 0.02f, size.height * 0.98f),
                alpha = 0.10f
            )
            // Lingkaran putih samar di kiri tengah.
            drawCircle(
                color = Color.White,
                radius = size.minDimension * 0.18f,
                center = Offset(size.width * 0.10f, size.height * 0.30f),
                alpha = 0.05f
            )
            // Kilau emas samar di kanan atas (di atas lingkaran tosca).
            drawCircle(
                color = GoldLight,
                radius = size.minDimension * 0.10f,
                center = Offset(size.width * 0.86f, size.height * 0.03f),
                alpha = 0.10f
            )
        }
        content()
    }
}

/**
 * Kartu standar: sudut 20dp, permukaan navy, garis tepi tipis, elevasi halus.
 * [borderColor] bisa diisi [GoldBorder] untuk kartu yang sedang terpilih
 * atau yang penting (ringkasan, ruangan aktif, akun aktif).
 *
 * Catatan: content memakai receiver ColumnScope — sama seperti Card
 * Material3 — supaya pemakaian di dalam kartu (mis. Modifier.align)
 * ter-compile dengan benar.
 */
@Composable
fun KantorCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CardBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        content = content
    )
}

/** Garis pemisah emas yang halus — gradasi emas yang memudar di ujung. */
@Composable
fun GoldDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(GoldGradient)
    )
}

/** Dot status kecil berwarna (dipakai di samping label status). */
@Composable
fun StatusDot(color: Color, size: Dp = 9.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Avatar lingkaran berbingkai emas tipis dengan inisial nama.
 * [accentColor] adalah warna aksen di dalam lingkaran (default tosca).
 */
@Composable
fun EmployeeAvatar(
    name: String,
    size: Dp = 52.dp,
    accentColor: Color = BrandTeal,
    modifier: Modifier = Modifier
) {
    val initials = name.trim().split(" ").filter { it.isNotEmpty() }
        .take(2).joinToString("") { it.first().uppercase() }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(CardSurfaceAlt, GradientTop)
                )
            )
            .border(BorderStroke(1.5.dp, Gold), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initials,
            style = MaterialTheme.typography.titleMedium,
            color = GoldLight,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Tombol utama: emas mewah dengan teks gelap, tinggi 52dp, sudut 16dp. */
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
            containerColor = Gold,
            contentColor = BrandAmberText,
            disabledContainerColor = Color(0xFF3A4A5E),
            disabledContentColor = Color(0xFF8FA3B8)
        ),
        content = content
    )
}

/** Tombol sekunder: garis tepi emas, teks emas, latar transparan. */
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
        border = BorderStroke(1.dp, Gold),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = GoldLight,
            disabledContentColor = Color(0xFF8FA3B8)
        ),
        content = content
    )
}
