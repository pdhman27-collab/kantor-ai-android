package com.muse.kantorai.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muse.kantorai.data.ConnectionStatus
import com.muse.kantorai.data.Employee
import com.muse.kantorai.data.WorkStatus
import com.muse.kantorai.ui.theme.BrandTeal
import com.muse.kantorai.ui.theme.CardSurface
import com.muse.kantorai.ui.theme.CardSurfaceAlt
import com.muse.kantorai.ui.theme.Gold
import com.muse.kantorai.ui.theme.GoldBorder
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted
import com.muse.kantorai.ui.theme.SuccessGreen
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Denah Kantor isometrik — seperti demo AI Office: lantai dilihat dari
 * atas dengan sudut isometrik, 8 ruangan/stasiun berupa balok dengan
 * meja + avatar inisial + nama + jabatan + dot status.
 *
 * Animasi ringan (satu infinite transition, siklus ~4 detik):
 * - avatar berdenyut/naik-turun pelan seperti sedang bekerja,
 * - dot status berdenyut sesuai statusnya,
 * - dua figur kecil berjalan pelan di lorong tengah,
 * - bintang emas berkilau pelan di sudut peta,
 * - ruangan dengan tugas aktif berdenyut halus di garis tepinya.
 * Gerakan pelan dan hemat baterai; ruangan tetap bisa di-tap.
 */

private data class RoomGeom(
    val employee: Employee,
    val centerX: Float,
    val diamondTopY: Float,
    val diamondW: Float,
    val diamondH: Float,
    val blockH: Float,
    val labelTopY: Float,
    val cellRect: Rect
)

private data class MapLayout(
    val rooms: List<RoomGeom>,
    val totalHeightPx: Float
)

private fun computeLayout(
    widthPx: Float,
    employees: List<Employee>,
    density: Density
): MapLayout {
    with(density) {
        val gapPx = 12.dp.toPx()
        val cellW = (widthPx - gapPx) / 2f
        val diamondW = cellW - 16.dp.toPx()
        val diamondH = diamondW * 0.5f
        val blockH = 14.dp.toPx()
        val labelH = 64.dp.toPx()
        val rowGap = 10.dp.toPx()
        val cellH = diamondH + blockH + labelH + rowGap
        val rooms = employees.mapIndexed { index, employee ->
            val col = index % 2
            val row = index / 2
            val left = col * (cellW + gapPx)
            val top = row * cellH
            RoomGeom(
                employee = employee,
                centerX = left + cellW / 2f,
                diamondTopY = top + 4.dp.toPx(),
                diamondW = diamondW,
                diamondH = diamondH,
                blockH = blockH,
                labelTopY = top + 4.dp.toPx() + diamondH + blockH + 8.dp.toPx(),
                cellRect = Rect(left, top, left + cellW, top + cellH)
            )
        }
        val rows = (employees.size + 1) / 2
        return MapLayout(rooms, rows * cellH)
    }
}

private fun diamondPath(centerX: Float, centerY: Float, w: Float, h: Float): Path {
    return Path().apply {
        moveTo(centerX, centerY - h / 2f)
        lineTo(centerX + w / 2f, centerY)
        lineTo(centerX, centerY + h / 2f)
        lineTo(centerX - w / 2f, centerY)
        close()
    }
}

private fun DrawScope.drawCenteredText(
    measurer: TextMeasurer,
    text: String,
    centerX: Float,
    topY: Float,
    style: TextStyle
) {
    val layout = measurer.measure(text, style)
    drawText(
        measurer,
        text,
        topLeft = Offset(centerX - layout.size.width / 2f, topY),
        style = style
    )
}

@Composable
fun OfficeMap(
    employees: List<Employee>,
    activeEmployeeId: String?,
    onEmployeeClick: (Employee) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val infinite = rememberInfiniteTransition(label = "officeMap")
    // Satu jam animasi 0..1 (siklus ~4,2 detik) — semua gerakan dihitung
    // dari nilai ini supaya hemat (tidak ada banyak animasi terpisah).
    val time by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mapTime"
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val layout = remember(widthPx, employees) {
            computeLayout(widthPx, employees, density)
        }
        val heightDp: Dp = with(density) { layout.totalHeightPx.toDp() }

        Canvas(
            modifier = Modifier
                .width(maxWidth)
                .height(heightDp)
                .pointerInput(layout) {
                    detectTapGestures { offset ->
                        layout.rooms.firstOrNull { it.cellRect.contains(offset) }
                            ?.let { onEmployeeClick(it.employee) }
                    }
                }
        ) {
            val angle = time * 2f * PI.toFloat()
            drawMapFloor(layout)
            drawWalkers(layout, angle)
            layout.rooms.forEachIndexed { index, room ->
                drawRoom(room, index, angle, textMeasurer, activeEmployeeId)
            }
            drawSparkle(size, angle)
        }
    }
}

/** Ubin lantai: pola belah ketupat sangat samar di seluruh peta. */
private fun DrawScope.drawMapFloor(layout: MapLayout) {
    val tileW = 46.dp.toPx()
    val tileH = tileW * 0.5f
    var row = 0
    var y = -tileH
    while (y < size.height + tileH) {
        var x = if (row % 2 == 0) -tileW else -tileW / 2f
        while (x < size.width + tileW) {
            drawPath(
                diamondPath(x + tileW / 2f, y + tileH / 2f, tileW, tileH),
                color = Color.White,
                alpha = if ((row % 2 == 0)) 0.025f else 0.045f
            )
            x += tileW
        }
        y += tileH / 2f
        row++
    }
    // Bingkai emas tipis di sekeliling peta.
    drawRoundRect(
        color = Gold,
        alpha = 0.35f,
        topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
        size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
        style = Stroke(width = 1.dp.toPx())
    )
}

private fun DrawScope.drawRoom(
    room: RoomGeom,
    index: Int,
    angle: Float,
    measurer: TextMeasurer,
    activeEmployeeId: String?
) {
    val employee = room.employee
    val cx = room.centerX
    val cy = room.diamondTopY + room.diamondH / 2f
    val w = room.diamondW
    val h = room.diamondH
    val blockH = room.blockH
    val phase = index * 0.9f
    val bob = sin(angle + phase) * 3.dp.toPx()
    val isActiveTask = employee.workStatus == WorkStatus.LAGI_KERJA
    val isActiveAccount = employee.id == activeEmployeeId

    // Sisi kiri & kanan balok (efek 3D).
    val leftFace = Path().apply {
        moveTo(cx - w / 2f, cy)
        lineTo(cx, cy + h / 2f)
        lineTo(cx, cy + h / 2f + blockH)
        lineTo(cx - w / 2f, cy + blockH)
        close()
    }
    val rightFace = Path().apply {
        moveTo(cx + w / 2f, cy)
        lineTo(cx, cy + h / 2f)
        lineTo(cx, cy + h / 2f + blockH)
        lineTo(cx + w / 2f, cy + blockH)
        close()
    }
    drawPath(leftFace, color = Color(0xFF0A1B2E))
    drawPath(rightFace, color = Color(0xFF14324A))
    // Permukaan atas balok.
    drawPath(diamondPath(cx, cy, w, h), color = CardSurfaceAlt)
    // Garis tepi: emas bila akun aktif / tugas aktif, putih samar bila biasa.
    val borderColor = when {
        isActiveAccount -> Gold
        isActiveTask -> Gold
        else -> GoldBorder
    }
    val borderAlpha = if (isActiveTask) {
        0.45f + 0.45f * abs(sin(angle * 1.5f + phase))
    } else {
        1f
    }
    drawPath(
        diamondPath(cx, cy, w, h),
        color = borderColor,
        alpha = borderAlpha,
        style = Stroke(width = if (isActiveAccount || isActiveTask) 2.dp.toPx() else 1.dp.toPx())
    )

    // Avatar berbingkai emas di atas meja (naik-turun pelan).
    val avatarR = 19.dp.toPx()
    val avatarCenter = Offset(cx, cy + bob)
    drawCircle(color = CardSurface, radius = avatarR, center = avatarCenter)
    drawCircle(
        color = Gold,
        radius = avatarR,
        center = avatarCenter,
        style = Stroke(width = 1.5.dp.toPx())
    )
    val initials = employee.name.trim().split(" ").filter { it.isNotEmpty() }
        .take(2).joinToString("") { it.first().uppercase() }
    val initialsStyle = TextStyle(color = GoldLight, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    val initialsLayout = measurer.measure(initials, initialsStyle)
    drawText(
        measurer,
        initials,
        topLeft = Offset(
            avatarCenter.x - initialsLayout.size.width / 2f,
            avatarCenter.y - initialsLayout.size.height / 2f
        ),
        style = initialsStyle
    )
    // Meja: garis tipis di bawah avatar.
    drawLine(
        color = BrandTeal,
        alpha = 0.55f,
        start = Offset(cx - 15.dp.toPx(), cy + 24.dp.toPx()),
        end = Offset(cx + 15.dp.toPx(), cy + 24.dp.toPx()),
        strokeWidth = 2.dp.toPx()
    )

    // Label di bawah balok: nama (emas), jabatan, dot + status.
    var labelY = room.labelTopY
    drawCenteredText(
        measurer,
        employee.name,
        cx,
        labelY,
        TextStyle(color = GoldLight, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    )
    labelY += 17.dp.toPx()
    drawCenteredText(
        measurer,
        employee.role,
        cx,
        labelY,
        TextStyle(color = OnDarkMuted, fontSize = 10.5.sp)
    )
    labelY += 16.dp.toPx()
    val statusColor = when (employee.connection) {
        ConnectionStatus.TERHUBUNG -> SuccessGreen
        ConnectionStatus.SIAP_INTERNAL -> BrandTeal
        ConnectionStatus.OFFLINE -> OnDarkMuted
    }
    val statusText = connectionLabel(employee)
    val statusStyle = TextStyle(color = OnDark, fontSize = 10.5.sp)
    val statusLayout = measurer.measure(statusText, statusStyle)
    val dotR = (4.dp.toPx() + 1.2.dp.toPx() * abs(sin(angle * 2f + phase)))
    val totalW = dotR * 2f + 4.dp.toPx() + statusLayout.size.width
    val startX = cx - totalW / 2f
    drawCircle(
        color = statusColor,
        radius = dotR,
        center = Offset(startX + dotR, labelY + statusLayout.size.height / 2f),
        alpha = 0.65f + 0.35f * abs(sin(angle * 2f + phase))
    )
    drawText(
        measurer,
        statusText,
        topLeft = Offset(startX + dotR * 2f + 4.dp.toPx(), labelY),
        style = statusStyle
    )
}

/** Dua figur kecil berjalan pelan di lorong tengah antar kolom. */
private fun DrawScope.drawWalkers(layout: MapLayout, angle: Float) {
    if (layout.rooms.isEmpty()) return
    val midX = size.width / 2f
    val totalH = layout.totalHeightPx
    val walkers = listOf(
        Triple(0.0f, BrandTeal, 1f), // turun
        Triple(0.5f, Gold, -1f) // naik
    )
    walkers.forEach { (offset, color, direction) ->
        val p = ((angle / (2f * PI.toFloat())) + offset) % 1f
        val y = if (direction > 0) p * totalH else (1f - p) * totalH
        val bobY = sin(angle * 3f + offset * 6f) * 2.dp.toPx()
        // Tubuh kecil + kepala.
        drawCircle(
            color = color,
            radius = 5.dp.toPx(),
            center = Offset(midX, y + bobY - 4.dp.toPx())
        )
        drawCircle(
            color = color,
            radius = 3.dp.toPx(),
            center = Offset(midX, y + bobY - 11.dp.toPx())
        )
    }
}

/** Bintang emas kecil berkilau pelan di sudut kanan atas peta. */
private fun DrawScope.drawSparkle(size: Size, angle: Float) {
    val alpha = 0.35f + 0.55f * abs(sin(angle * 1.2f))
    val cx = size.width - 22.dp.toPx()
    val cy = 20.dp.toPx()
    val r = 7.dp.toPx()
    val star = Path().apply {
        moveTo(cx, cy - r)
        lineTo(cx + r * 0.28f, cy - r * 0.28f)
        lineTo(cx + r, cy)
        lineTo(cx + r * 0.28f, cy + r * 0.28f)
        lineTo(cx, cy + r)
        lineTo(cx - r * 0.28f, cy + r * 0.28f)
        lineTo(cx - r, cy)
        lineTo(cx - r * 0.28f, cy - r * 0.28f)
        close()
    }
    drawPath(star, color = GoldLight, alpha = alpha)
}
