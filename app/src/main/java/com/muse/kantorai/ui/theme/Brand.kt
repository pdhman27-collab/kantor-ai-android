package com.muse.kantorai.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muse.kantorai.R

/**
 * Palet merek Kantor Muse — CERAH (tema cerah v1.1.4): putih hangat /
 * krem muda dengan aksen EMAS mewah. Emas dipakai hemat: nama penting,
 * garis tepi kartu terpilih, ikon, tombol utama, dan kilau halus di latar.
 */

// Gradasi latar CERAH (tema cerah v1.1.4): putih hangat → krem muda → krem.
val GradientTop = Color(0xFFFFFBF2)
val GradientMid = Color(0xFFFBF0DC)
val GradientBottom = Color(0xFFF5E6C8)

// Teks di atas latar terang. Nama-nama variabel dipertahankan (dipakai
// di semua layar) — nilainya kini GELAP di atas TERANG, bukan sebaliknya.
val OnDark = Color(0xFF2B2118)
val OnDarkMuted = Color(0xFF7C6E5B)

// Permukaan kartu: putih hangat dengan garis tepi cokelat sangat tipis.
val CardSurface = Color(0xFFFFFDF7)
val CardSurfaceAlt = Color(0xFFF8EDDC)
val CardBorder = Color(0x1A000000)

// Emas mewah (tetap — aksen kemewahan di tema cerah).
val Gold = Color(0xFFD4AF37)
val GoldLight = Color(0xFF8A6D1B) // emas gelap — terbaca di atas krem
val GoldDeep = Color(0xFF9A7B1E)
val GoldBorder = Color(0x59D4AF37) // emas ~35% — garis tepi kartu terpilih
val GoldTint = Color(0x14D4AF37) // emas ~8% — latar chip/pill
val GoldTextOnDark = GoldLight

// Aksen merek.
val BrandAmber = Color(0xFFF2A541)
val BrandAmberText = Color(0xFF241A05) // teks gelap di atas tombol emas
val BrandTeal = Color(0xFF2EC4B6)
val BrandTealDark = Color(0xFF0F766E) // gelembung chat pemilik
val SuccessGreen = Color(0xFF1E8E5A)
val DangerSoft = Color(0xFFD23B3B)
val LockedSurface = Color(0xFFFDECEC)

/** Gradasi emas horizontal — untuk divider dan kilau. */
val GoldGradient: Brush
    get() = Brush.horizontalGradient(
        listOf(Color.Transparent, Gold, Color.Transparent)
    )

/**
 * Latar bersama untuk SEMUA layar: gradasi vertikal putih hangat → krem,
 * lingkaran dekoratif transparan, plus kilau emas yang sangat samar
 * di sudut kanan atas. Satu background yang sama di semua layar supaya
 * adegan terasa menyatu (tema cerah v1.1.4).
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
                alpha = 0.10f
            )
            // Lingkaran emas di kiri bawah.
            drawCircle(
                color = Gold,
                radius = size.minDimension * 0.30f,
                center = Offset(size.width * 0.02f, size.height * 0.98f),
                alpha = 0.12f
            )
            // Lingkaran cokelat samar di kiri tengah.
            drawCircle(
                color = Color(0xFF8A6D3B),
                radius = size.minDimension * 0.18f,
                center = Offset(size.width * 0.10f, size.height * 0.30f),
                alpha = 0.05f
            )
            // Kilau emas samar di kanan atas (di atas lingkaran tosca).
            drawCircle(
                color = GoldLight,
                radius = size.minDimension * 0.10f,
                center = Offset(size.width * 0.86f, size.height * 0.03f),
                alpha = 0.12f
            )
        }
        content()
    }
}

/**
 * Kartu standar: sudut 20dp, permukaan putih hangat, garis tepi tipis, elevasi halus.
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
 * Gambar karakter 3D (gaya film animasi, Pixar-like) untuk karyawan
 * tetap — drawable avatar_*.png (512x512) di res/drawable.
 * Akun Muse milik pemilik (id "acc_...") dan entri legacy "emp_muse"
 * memakai avatar_muse. Agen kustom (wizard), Muse eksternal, dan ID
 * yang tidak dikenal mengembalikan null → pakai inisial huruf.
 */
fun avatarResFor(employeeId: String): Int? = when {
    employeeId == "emp_ara" -> R.drawable.avatar_ara
    employeeId == "emp_bimo" -> R.drawable.avatar_bimo
    employeeId == "emp_citra" -> R.drawable.avatar_citra
    employeeId == "emp_damar" -> R.drawable.avatar_damar
    employeeId == "emp_elara" -> R.drawable.avatar_elara
    employeeId == "emp_faris" -> R.drawable.avatar_faris
    employeeId == "emp_galih" -> R.drawable.avatar_galih
    employeeId == "emp_muse" || employeeId.startsWith("acc_") -> R.drawable.avatar_muse
    else -> null
}

/**
 * Avatar lingkaran berbingkai emas tipis.
 * Bila [employeeId] punya gambar karakter ([avatarResFor]), gambar itu
 * yang tampil (bulat, crop, bingkai emas). Bila tidak ada gambar
 * (agen kustom / akun tambahan / Muse eksternal), fallback ke inisial
 * nama di atas gradasi navy — perilaku lama yang tetap dipertahankan.
 * [accentColor] adalah warna aksen di dalam lingkaran (default tosca).
 */
@Composable
fun EmployeeAvatar(
    name: String,
    size: Dp = 52.dp,
    accentColor: Color = BrandTeal,
    modifier: Modifier = Modifier,
    employeeId: String? = null
) {
    val imageRes = employeeId?.let { avatarResFor(it) }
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
        if (imageRes != null) {
            Image(
                painter = painterResource(imageRes),
                contentDescription = "Avatar $name",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                initials,
                style = MaterialTheme.typography.titleMedium,
                color = GoldLight,
                fontWeight = FontWeight.Bold
            )
        }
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
