package com.muse.kantorai.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muse.kantorai.R
import com.muse.kantorai.data.ChatMessage
import com.muse.kantorai.data.ConnectionStatus
import com.muse.kantorai.data.Employee
import com.muse.kantorai.data.SeedData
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
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Denah Kantor isometrik — SATU adegan kantor yang utuh, seperti demo
 * AI Office: lantai dilihat dari atas dengan sudut isometrik, 8 ruangan/
 * stasiun berupa balok dengan meja + karakter 3D + nama + jabatan + dot
 * status. Latar, lantai, ruangan, dan semua animasi menyatu: pencahayaan
 * yang sama (dari atas — permukaan atas balok paling terang), bayangan
 * lembut di lantai di bawah setiap balok dan karakter, tanpa garis keras
 * atau bingkai di antara lapisan. Semua elemen memakai palet tema cerah
 * yang sama supaya tidak ada yang terasa "nempel" dari luar.
 *
 * Animasi ringan (satu infinite transition, siklus ~4,2 detik + satu
 * nilai jalan 24 detik di transisi yang sama):
 * - ruangan melayang naik-turun pelan dengan fase berbeda tiap ruangan,
 *   garis tepi ruangan bertugas aktif tetap berdenyut;
 * - karakter di ruangan bergerak terus: kerja = mengetik cepat +
 *   laptop + titik berkedip, idle = napas pelan + aktivitas bebas
 *   (☕🚶💬🧘📱), offline = tidur (merunduk + "Zzz" melayang);
 * - 2–3 figur karakter berjalan pelan di lorong tengah (gambar avatar,
 *   bukan titik), bolak-balik dengan jeda di ujung;
 * - saat ada yang berbicara di Obrolan, pembicara + yang di-@mention
 *   (atau yang terakhir aktif) berkumpul di tengah seperti mengobrol,
 *   lalu kembali pelan ke ruangan masing-masing;
 * - tap karakter → lompat sapaan singkat lalu Obrolan terbuka;
 * - bintang emas berkilau pelan di sudut peta.
 * Gerakan pelan dan hemat baterai. Frekuensi sinus dipakai kelipatan
 * bulat dari sudut putaran (atau 1,5x dengan abs) supaya tidak ada
 * lompatan saat siklus 4,2 detik berulang.
 *
 * Ruangan bisa DIPINDAH: tekan-lama lalu seret ruangan ke posisi
 * ruangan lain untuk menukar tempatnya (urutan disimpan lokal +
 * Firestore lewat onRoomsReordered).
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

/**
 * Aktivitas bebas karakter idle — dipilih deterministik dari ID karakter
 * + slot waktu ~2 menit, jadi berganti-ganti sendiri tanpa acak per frame.
 */
private enum class IdleActivity(val icon: String?) {
    KOPI("☕"), JALAN("🚶"), NGOBROL("💬"), REGANG("🧘"), PONSEL("📱"), SANTAI(null)
}

private val IDLE_ACTIVITIES = IdleActivity.values()

/** Semua transformasi animasi satu ruangan, dihitung per frame. */
private data class RoomAnim(
    val bitmap: ImageBitmap?,
    val lift: Offset = Offset.Zero,
    val alpha: Float = 1f,
    val avatarOffset: Offset = Offset.Zero,
    val avatarRotation: Float = 0f,
    val avatarScale: Float = 1f,
    val roomBobY: Float = 0f,
    val workMode: Boolean = false,
    val sleeping: Boolean = false,
    val activityIcon: String? = null
)

private const val MUSE_BITMAP_KEY = "__muse__"

/** Gambar avatar karakter (PNG transparan) untuk satu karyawan. */
private fun avatarBitmap(bitmaps: Map<String, ImageBitmap>, employeeId: String): ImageBitmap? {
    bitmaps[employeeId]?.let { return it }
    // Akun Muse (lama maupun tambahan dari wizard) memakai avatar Muse.
    if (employeeId.startsWith("acc_") || employeeId == "emp_muse") return bitmaps[MUSE_BITMAP_KEY]
    return null
}

@Composable
fun OfficeMap(
    employees: List<Employee>,
    activeEmployeeId: String?,
    onEmployeeClick: (Employee) -> Unit,
    modifier: Modifier = Modifier,
    messages: List<ChatMessage> = emptyList(),
    onRoomsReordered: (String, String) -> Unit = { _, _ -> }
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val context = LocalContext.current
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
    // Jam kedua di transisi yang sama (siklus 24 detik) untuk figur yang
    // berjalan di lorong — bolak-balik pelan dengan jeda di ujung.
    val walkTime by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "walkTime"
    )

    // Bitmap karakter 3D (dimuat sekali; PNG latar transparan).
    val avatarBitmaps = remember(context) {
        listOf(
            "emp_ara" to R.drawable.avatar_ara,
            "emp_bimo" to R.drawable.avatar_bimo,
            "emp_citra" to R.drawable.avatar_citra,
            "emp_damar" to R.drawable.avatar_damar,
            "emp_elara" to R.drawable.avatar_elara,
            "emp_faris" to R.drawable.avatar_faris,
            "emp_galih" to R.drawable.avatar_galih,
            MUSE_BITMAP_KEY to R.drawable.avatar_muse
        ).mapNotNull { (id, res) ->
            BitmapFactory.decodeResource(context.resources, res)
                ?.asImageBitmap()?.let { id to it }
        }.toMap()
    }

    // --- Sapaan saat di-tap: lompat kecil lalu Obrolan terbuka. ---
    var greetId by remember { mutableStateOf<String?>(null) }
    var greetNonce by remember { mutableStateOf(0) }
    var pendingChat by remember { mutableStateOf<Employee?>(null) }
    val greetAnim = remember { Animatable(0f) }
    LaunchedEffect(greetId, greetNonce) {
        if (greetId == null) return@LaunchedEffect
        greetAnim.snapTo(0f)
        greetAnim.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        greetAnim.snapTo(0f)
        greetId = null
        pendingChat?.let { onEmployeeClick(it) }
        pendingChat = null
    }

    // --- Bangun dari tidur: OFFLINE -> online (heartbeat baru masuk). ---
    var wakeId by remember { mutableStateOf<String?>(null) }
    val wakeAnim = remember { Animatable(1f) }
    var prevOffline by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(employees) {
        val nowOffline = employees
            .filter { it.connection == ConnectionStatus.OFFLINE }
            .map { it.id }.toSet()
        val woke = prevOffline - nowOffline
        prevOffline = nowOffline
        if (woke.isNotEmpty()) wakeId = woke.first()
    }
    LaunchedEffect(wakeId) {
        if (wakeId == null) return@LaunchedEffect
        wakeAnim.snapTo(0f)
        wakeAnim.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        wakeId = null
    }

    // --- Berkumpul saat ada yang berbicara di Obrolan Kantor. ---
    // Pusat kerumunan: pembicara terakhir + penerima @mention; kalau
    // tidak ada @mention, karakter yang terakhir aktif di chat.
    val lastMessage = messages.lastOrNull { !it.isSystem }
    val gatherIds = remember(lastMessage, employees) {
        if (lastMessage == null) {
            emptyList()
        } else {
            val ids = mutableListOf<String>()
            if (lastMessage.senderId != SeedData.OWNER_ID) ids += lastMessage.senderId
            lastMessage.mentions.mapNotNull { name ->
                employees.firstOrNull { it.name == name }?.id
            }.forEach { if (it !in ids) ids += it }
            if (ids.size < 3) {
                messages.asReversed()
                    .filter { !it.isSystem }
                    .map { it.senderId }
                    .filter { it != SeedData.OWNER_ID && it !in ids }
                    .take(3 - ids.size)
                    .forEach { ids += it }
            }
            ids.take(3)
        }
    }
    // Obrolan dianggap selesai bila tidak ada pesan baru selama 60 detik.
    var gatherExpired by remember { mutableStateOf(false) }
    LaunchedEffect(lastMessage?.id) {
        gatherExpired = false
        delay(60_000)
        gatherExpired = true
    }
    val gatherActive = lastMessage != null && !gatherExpired
    val gatherAnim = remember { Animatable(0f) }
    LaunchedEffect(gatherActive) {
        gatherAnim.animateTo(
            if (gatherActive) 1f else 0f,
            tween(if (gatherActive) 1500 else 2500, easing = FastOutSlowInEasing)
        )
    }

    // --- Seret ruangan (tekan-lama lalu seret ke ruangan lain). ---
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragStartPointer by remember { mutableStateOf(Offset.Zero) }
    var dragPointer by remember { mutableStateOf(Offset.Zero) }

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
                        val room = layout.rooms.firstOrNull { it.cellRect.contains(offset) }
                            ?: return@detectTapGestures
                        greetId = room.employee.id
                        greetNonce++
                        pendingChat = room.employee
                    }
                }
                .pointerInput(layout) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            val room = layout.rooms.firstOrNull { it.cellRect.contains(offset) }
                            if (room != null) {
                                dragId = room.employee.id
                                dragStartPointer = offset
                                dragPointer = offset
                            }
                        },
                        onDrag = { change, _ ->
                            if (dragId != null) dragPointer = change.position
                        },
                        onDragEnd = {
                            val fromId = dragId
                            dragId = null
                            if (fromId != null) {
                                val target = layout.rooms.firstOrNull {
                                    it.employee.id != fromId && it.cellRect.contains(dragPointer)
                                }
                                if (target != null) onRoomsReordered(fromId, target.employee.id)
                            }
                        },
                        onDragCancel = { dragId = null }
                    )
                }
        ) {
            val angle = time * 2f * PI.toFloat()
            val gatherProgress = gatherAnim.value
            drawMapFloor()
            drawWalkers(layout, walkTime, angle, gatherProgress, avatarBitmaps)
            // Slot berkumpul: segitiga kecil di tengah peta.
            val gatherCenter = Offset(size.width / 2f, layout.totalHeightPx / 2f)
            val gatherSlots = gatherIds.mapIndexed { i, id ->
                val a = (-90f + i * 120f) * (PI.toFloat() / 180f)
                id to (gatherCenter + Offset(cos(a) * 54.dp.toPx(), sin(a) * 54.dp.toPx()))
            }.toMap()

            val draggedRoom = layout.rooms.firstOrNull { it.employee.id == dragId }
            layout.rooms.forEachIndexed { index, room ->
                if (room.employee.id == dragId) return@forEachIndexed
                drawRoom(
                    room, index, angle, textMeasurer, activeEmployeeId,
                    buildRoomAnim(
                        room, layout.rooms, index, angle, gatherSlots, gatherProgress,
                        greetId, greetAnim.value, wakeId, wakeAnim.value, avatarBitmaps
                    )
                )
            }
            // Ruangan yang diseret digambar terakhir (di atas yang lain).
            draggedRoom?.let { room ->
                val index = layout.rooms.indexOf(room)
                drawRoom(
                    room, index, angle, textMeasurer, activeEmployeeId,
                    buildRoomAnim(
                        room, layout.rooms, index, angle, gatherSlots, gatherProgress,
                        greetId, greetAnim.value, wakeId, wakeAnim.value, avatarBitmaps,
                        lift = dragPointer - dragStartPointer, alpha = 0.85f
                    )
                )
            }
            // Sorot slot tujuan saat menyeret (berdenyut emas).
            if (dragId != null) {
                val target = layout.rooms.firstOrNull {
                    it.employee.id != dragId && it.cellRect.contains(dragPointer)
                }
                target?.let {
                    drawRoundRect(
                        color = Gold,
                        alpha = 0.45f + 0.35f * abs(sin(angle * 2f)),
                        topLeft = Offset(it.cellRect.left + 4.dp.toPx(), it.cellRect.top + 4.dp.toPx()),
                        size = Size(it.cellRect.width - 8.dp.toPx(), it.cellRect.height - 8.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
            drawSparkle(size, angle)
        }
    }
}

/**
 * Semua transformasi animasi satu ruangan untuk frame ini: melayang
 * balok, napas avatar (kerja/idle/tidur), aktivitas bebas idle,
 * berkumpul saat ngobrol, sapaan, bangun dari tidur, posisi tidur.
 */
private fun DrawScope.buildRoomAnim(
    room: RoomGeom,
    rooms: List<RoomGeom>,
    index: Int,
    angle: Float,
    gatherSlots: Map<String, Offset>,
    gatherProgress: Float,
    greetId: String?,
    greetProgress: Float,
    wakeId: String?,
    wakeProgress: Float,
    bitmaps: Map<String, ImageBitmap>,
    lift: Offset = Offset.Zero,
    alpha: Float = 1f
): RoomAnim {
    val employee = room.employee
    val sleeping = employee.connection == ConnectionStatus.OFFLINE
    val workMode = !sleeping && employee.workStatus == WorkStatus.LAGI_KERJA
    val phase = index * 0.9f
    // Balok melayang pelan (frekuensi 1x supaya mulus saat siklus berulang).
    val roomBobY = sin(angle + index * 1.7f) * 5.dp.toPx()

    var avatarOffset = Offset.Zero
    var avatarRotation = 0f
    var avatarScale = 1f
    var activityIcon: String? = null

    // Napas avatar — kerja: cepat & bersemangat; idle: pelan; tidur:
    // sangat pelan. Frekuensi kelipatan bulat supaya tidak melompat.
    val bobFreq = if (workMode) 2f else 1f
    val bobAmp = when {
        sleeping -> 1.5.dp.toPx()
        workMode -> 4.dp.toPx()
        else -> 2.dp.toPx()
    }
    avatarOffset += Offset(0f, sin(angle * bobFreq + phase) * bobAmp)

    // Aktivitas bebas — hanya yang benar-benar tidak punya tugas aktif.
    if (!sleeping && !workMode) {
        val seed = employee.id.hashCode() + (System.currentTimeMillis() / 120_000L).toInt()
        when (IDLE_ACTIVITIES[abs(seed) % IDLE_ACTIVITIES.size]) {
            IdleActivity.KOPI -> { activityIcon = "☕"; avatarRotation = 6f }
            IdleActivity.JALAN -> {
                activityIcon = "🚶"
                avatarOffset += Offset(
                    cos(angle + phase) * 12.dp.toPx(),
                    sin(angle + phase) * 7.dp.toPx()
                )
            }
            IdleActivity.NGOBROL -> {
                activityIcon = "💬"
                val neighbor = rooms.filter {
                    it.employee.id != employee.id &&
                        it.employee.connection != ConnectionStatus.OFFLINE &&
                        it.employee.workStatus != WorkStatus.LAGI_KERJA
                }.minByOrNull { abs(it.centerX - room.centerX) }
                if (neighbor != null) {
                    avatarRotation = if (neighbor.centerX > room.centerX) 7f else -7f
                }
            }
            IdleActivity.REGANG -> {
                activityIcon = "🧘"
                avatarScale *= 1f + 0.05f * sin(angle + phase)
            }
            IdleActivity.PONSEL -> { activityIcon = "📱"; avatarRotation = 10f }
            IdleActivity.SANTAI -> { /* napas pelan saja */ }
        }
    }

    // Berkumpul saat ada yang berbicara: avatar melayang ke formasi di
    // tengah peta dan condong ke arah kerumunan (balok tetap di tempat).
    val homeAvatarCenter = Offset(room.centerX, room.diamondTopY + room.diamondH / 2f)
    val slot = gatherSlots[employee.id]
    if (slot != null && gatherProgress > 0f && !sleeping) {
        avatarOffset += (slot - homeAvatarCenter) * gatherProgress
        avatarRotation += (if (homeAvatarCenter.x < slot.x) 5f else -5f) * gatherProgress
    }

    // Sapaan: lompat kecil saat di-tap.
    if (employee.id == greetId) {
        val bounce = sin(greetProgress * PI.toFloat())
        avatarScale *= 1f + 0.22f * bounce
        avatarOffset += Offset(0f, -bounce * 10.dp.toPx())
    }

    // Bangun dari tidur: naik dari merunduk ke tegak.
    if (employee.id == wakeId) {
        avatarScale *= 0.82f + 0.18f * wakeProgress
        avatarOffset += Offset(0f, -(1f - wakeProgress) * 5.dp.toPx())
    }

    // Tidur: merunduk, mengecil sedikit, kartu meredup.
    val finalAlpha = if (sleeping) alpha * 0.6f else alpha
    if (sleeping) {
        avatarRotation += 12f
        avatarOffset += Offset(0f, 5.dp.toPx())
        avatarScale *= 0.92f
    }

    return RoomAnim(
        bitmap = avatarBitmap(bitmaps, employee.id),
        lift = lift,
        alpha = finalAlpha,
        avatarOffset = avatarOffset,
        avatarRotation = avatarRotation,
        avatarScale = avatarScale,
        roomBobY = roomBobY,
        workMode = workMode,
        sleeping = sleeping,
        activityIcon = activityIcon
    )
}

/**
 * Ubin lantai: pola belah ketupat cokelat sangat samar di seluruh peta.
 * TIDAK ada bingkai keras di sekeliling peta — latar, lantai, dan
 * ruangan menyatu sebagai satu adegan.
 */
private fun DrawScope.drawMapFloor() {
    val tileW = 46.dp.toPx()
    val tileH = tileW * 0.5f
    var row = 0
    var y = -tileH
    while (y < size.height + tileH) {
        var x = if (row % 2 == 0) -tileW else -tileW / 2f
        while (x < size.width + tileW) {
            drawPath(
                diamondPath(x + tileW / 2f, y + tileH / 2f, tileW, tileH),
                color = Color(0xFF8A6D3B),
                alpha = if (row % 2 == 0) 0.04f else 0.07f
            )
            x += tileW
        }
        y += tileH / 2f
        row++
    }
}

private fun DrawScope.drawRoom(
    room: RoomGeom,
    index: Int,
    angle: Float,
    measurer: TextMeasurer,
    activeEmployeeId: String?,
    anim: RoomAnim
) {
    val employee = room.employee
    val cx = room.centerX + anim.lift.x
    val cy = room.diamondTopY + room.diamondH / 2f + anim.roomBobY + anim.lift.y
    val w = room.diamondW
    val h = room.diamondH
    val blockH = room.blockH
    val phase = index * 0.9f
    val isActiveTask = employee.workStatus == WorkStatus.LAGI_KERJA
    val isActiveAccount = employee.id == activeEmployeeId
    val alpha = anim.alpha

    // Bayangan lembut balok di lantai — tetap di posisi asal (lantai
    // tidak ikut melayang), supaya ruangan "duduk" di bidang yang sama.
    drawOval(
        color = Color(0xFF8A6D3B),
        alpha = 0.10f * alpha,
        topLeft = Offset(room.centerX - w * 0.42f, room.diamondTopY + h / 2f + blockH - 1.dp.toPx()),
        size = Size(w * 0.84f, 11.dp.toPx())
    )

    // Sisi kiri & kanan balok (efek 3D, pencahayaan dari atas: permukaan
    // atas paling terang, sisi kanan sedikit lebih gelap).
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
    drawPath(leftFace, color = Color(0xFFE9DCC0), alpha = alpha)
    drawPath(rightFace, color = Color(0xFFDCC9A4), alpha = alpha)
    // Permukaan atas balok.
    drawPath(diamondPath(cx, cy, w, h), color = Color(0xFFFFFEF9), alpha = alpha)
    // Garis tepi: emas penuh bila akun aktif, emas bila tugas aktif,
    // emas tipis bila biasa. Tugas aktif tetap berdenyut.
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
        alpha = borderAlpha * alpha,
        style = Stroke(width = if (isActiveAccount || isActiveTask) 2.dp.toPx() else 1.dp.toPx())
    )

    // Karakter 3D di atas meja (PNG transparan, bingkai emas tipis).
    // Gambar langsung di atas background aplikasi — tanpa kotak terang
    // di belakangnya — supaya menyatu dengan adegan.
    val avatarR = 19.dp.toPx()
    val avatarCenter = Offset(cx + anim.avatarOffset.x, cy + anim.avatarOffset.y)
    withTransform({
        rotate(anim.avatarRotation, pivot = avatarCenter)
        scale(anim.avatarScale, anim.avatarScale, pivot = avatarCenter)
    }) {
        if (anim.bitmap != null) {
            drawCircle(color = CardSurface, radius = avatarR, center = avatarCenter)
            clipPath(Path().apply {
                addOval(Rect(avatarCenter - Offset(avatarR, avatarR), Size(avatarR * 2f, avatarR * 2f)))
            }) {
                drawImage(
                    image = anim.bitmap,
                    dstOffset = IntOffset(
                        (avatarCenter.x - avatarR).toInt(),
                        (avatarCenter.y - avatarR).toInt()
                    ),
                    dstSize = IntSize((avatarR * 2).toInt(), (avatarR * 2).toInt())
                )
            }
        } else {
            // Fallback: agen kustom / akun tanpa gambar tetap pakai inisial.
            drawCircle(color = CardSurfaceAlt, radius = avatarR, center = avatarCenter)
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
        }
        drawCircle(
            color = Gold,
            radius = avatarR,
            center = avatarCenter,
            style = Stroke(width = 1.5.dp.toPx())
        )
    }

    // "Zzz" melayang pelan di atas karakter yang tidur; ikon aktivitas
    // bebas di atas karakter idle (mis. ☕ saat minum kopi).
    val iconText = when {
        anim.sleeping -> "Zzz"
        anim.activityIcon != null -> anim.activityIcon
        else -> null
    }
    if (iconText != null) {
        val iconStyle = TextStyle(
            color = if (anim.sleeping) OnDarkMuted else OnDark,
            fontSize = if (anim.sleeping) 11.sp else 13.sp,
            fontWeight = FontWeight.Bold
        )
        val iconLayout = measurer.measure(iconText, iconStyle)
        val iconY = avatarCenter.y - avatarR - 16.dp.toPx() + sin(angle + phase) * 3.dp.toPx()
        val iconAlpha = if (anim.sleeping) {
            0.55f + 0.45f * abs(sin(angle + phase))
        } else {
            0.9f
        }
        drawText(
            measurer,
            iconText,
            topLeft = Offset(avatarCenter.x - iconLayout.size.width / 2f, iconY),
            style = iconStyle,
            alpha = iconAlpha * alpha
        )
    }

    // Meja: garis tipis di bawah avatar.
    drawLine(
        color = BrandTeal,
        alpha = 0.55f * alpha,
        start = Offset(cx - 15.dp.toPx(), cy + 24.dp.toPx()),
        end = Offset(cx + 15.dp.toPx(), cy + 24.dp.toPx()),
        strokeWidth = 2.dp.toPx()
    )
    // Laptop di depan karakter yang sedang bekerja + dua titik mengetik
    // yang berkedip bergantian.
    if (anim.workMode) {
        drawRoundRect(
            color = BrandTeal,
            topLeft = Offset(cx - 13.dp.toPx(), cy + 19.dp.toPx()),
            size = Size(26.dp.toPx(), 10.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            alpha = 0.95f * alpha
        )
        val dotA = 0.35f + 0.65f * abs(sin(angle * 4f + phase))
        val dotB = 0.35f + 0.65f * abs(sin(angle * 4f + phase + PI.toFloat()))
        drawCircle(
            color = Gold,
            radius = 1.6.dp.toPx(),
            center = Offset(cx - 5.dp.toPx(), cy + 24.dp.toPx()),
            alpha = dotA * alpha
        )
        drawCircle(
            color = Color.White,
            radius = 1.6.dp.toPx(),
            center = Offset(cx + 5.dp.toPx(), cy + 24.dp.toPx()),
            alpha = dotB * alpha
        )
    }

    // Label di bawah balok: nama (emas), jabatan, dot + status.
    // Label ikut terangkat saat ruangan diseret; meredup saat tidur.
    var labelY = room.labelTopY + anim.lift.y
    drawCenteredText(
        measurer,
        employee.name,
        cx,
        labelY,
        TextStyle(
            color = if (anim.sleeping) OnDarkMuted else GoldLight,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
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
        alpha = (0.65f + 0.35f * abs(sin(angle * 2f + phase))) * alpha
    )
    drawText(
        measurer,
        statusText,
        topLeft = Offset(startX + dotR * 2f + 4.dp.toPx(), labelY),
        style = statusStyle,
        alpha = alpha
    )
}

/**
 * Tiga figur karakter kecil berjalan pelan di lorong tengah antar kolom
 * — memakai gambar avatar (bukan titik abstrak), bolak-balik dengan
 * jeda di ujung (gelombang segitiga yang dihaluskan). Masing-masing
 * memberi bayangan lembut di lantai. Saat karakter berkumpul untuk
 * mengobrol, figur berjalan memudar supaya tidak bertabrakan.
 */
private fun DrawScope.drawWalkers(
    layout: MapLayout,
    walkTime: Float,
    angle: Float,
    gatherProgress: Float,
    bitmaps: Map<String, ImageBitmap>
) {
    if (layout.rooms.isEmpty()) return
    val midX = size.width / 2f
    val totalH = layout.totalHeightPx
    val walkers = listOf(
        Triple("emp_bimo", 0.0f, 10.dp.toPx()),
        Triple("emp_faris", 0.33f, -8.dp.toPx()),
        Triple("emp_citra", 0.66f, 6.dp.toPx())
    )
    val walkAlpha = (1f - gatherProgress * 0.85f).coerceIn(0f, 1f)
    walkers.forEach { (id, offset, xSway) ->
        val bitmap = avatarBitmap(bitmaps, id) ?: return@forEach
        val t = (walkTime + offset) % 1f
        val pRaw = if (t < 0.5f) t * 2f else 2f - t * 2f
        val p = pRaw * pRaw * (3f - 2f * pRaw) // smoothstep — lambat di ujung
        val bobY = sin(angle * 3f + offset * 6f) * 2.dp.toPx()
        val r = 10.dp.toPx()
        val center = Offset(midX + xSway, p * totalH + bobY)
        // Bayangan lembut di lantai.
        drawOval(
            color = Color(0xFF8A6D3B),
            alpha = 0.10f * walkAlpha,
            topLeft = Offset(center.x - r, center.y + r - 2.dp.toPx()),
            size = Size(r * 2f, 5.dp.toPx())
        )
        clipPath(Path().apply {
            addOval(Rect(center - Offset(r, r), Size(r * 2f, r * 2f)))
        }) {
            drawImage(
                image = bitmap,
                dstOffset = IntOffset((center.x - r).toInt(), (center.y - r).toInt()),
                dstSize = IntSize((r * 2).toInt(), (r * 2).toInt()),
                alpha = walkAlpha
            )
        }
        drawCircle(
            color = Gold,
            radius = r,
            center = center,
            style = Stroke(width = 1.dp.toPx()),
            alpha = walkAlpha
        )
    }
}

/** Bintang emas kecil berkilau pelan di sudut kanan atas peta. */
private fun DrawScope.drawSparkle(size: Size, angle: Float) {
    val alpha = 0.35f + 0.55f * abs(sin(angle * 1.5f))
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
