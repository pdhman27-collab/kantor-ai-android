package com.muse.kantorai.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.data.ApprovalStatus
import com.muse.kantorai.data.ConnectionStatus
import com.muse.kantorai.data.Employee
import com.muse.kantorai.data.TaskStatus
import com.muse.kantorai.data.WorkStatus
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.theme.BrandAmber
import com.muse.kantorai.ui.theme.BrandTeal
import com.muse.kantorai.ui.theme.CardBorder
import com.muse.kantorai.ui.theme.CardSurface
import com.muse.kantorai.ui.theme.Gold
import com.muse.kantorai.ui.theme.GoldBorder
import com.muse.kantorai.ui.theme.GoldDivider
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.GoldTint
import com.muse.kantorai.ui.theme.KantorBackground
import com.muse.kantorai.ui.theme.KantorCard
import com.muse.kantorai.ui.theme.KantorPrimaryButton
import com.muse.kantorai.ui.theme.KantorSecondaryButton
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted
import com.muse.kantorai.ui.theme.StatusDot
import com.muse.kantorai.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Label koneksi — karyawan internal SELALU "Siap (internal)",
 * karena mereka bukan koneksi live. "Terhubung" hanya untuk
 * Muse eksternal yang bergabung lewat undangan.
 */
fun connectionLabel(employee: Employee): String = when (employee.connection) {
    ConnectionStatus.SIAP_INTERNAL -> "Siap (internal)"
    ConnectionStatus.TERHUBUNG -> "Terhubung"
    ConnectionStatus.OFFLINE -> "Offline"
}

fun workLabel(work: WorkStatus): String = when (work) {
    WorkStatus.LAGI_KERJA -> "Lagi kerja"
    WorkStatus.MENUNGGU -> "Menunggu"
    WorkStatus.SELESAI -> "Selesai"
}

fun taskStatusLabel(status: TaskStatus): String = when (status) {
    TaskStatus.MENUNGGU -> "Menunggu"
    TaskStatus.LAGI_KERJA -> "Lagi kerja"
    TaskStatus.SELESAI -> "Selesai"
    TaskStatus.BUTUH_PERSETUJUAN -> "Butuh persetujuan"
}

private fun taskStatusColor(status: TaskStatus): Color = when (status) {
    TaskStatus.SELESAI -> SuccessGreen
    TaskStatus.BUTUH_PERSETUJUAN -> GoldLight
    TaskStatus.LAGI_KERJA -> BrandTeal
    TaskStatus.MENUNGGU -> OnDarkMuted
}

private val dateFormat = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))
private val dateOnlyFormat = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))

/** Denah Kantor: ringkasan mewah, peta isometrik, pengaturan, tugas, persetujuan. */
@Composable
fun OfficeScreen(vm: KantorViewModel, onOpenChat: () -> Unit = {}) {
    val state by vm.state.collectAsStateWithLifecycle()
    val creators by vm.creators.collectAsStateWithLifecycle()
    val activeCreatorId by vm.activeCreatorId.collectAsStateWithLifecycle()
    val internalReady = state.employees.count { it.kind == com.muse.kantorai.data.EmployeeKind.INTERNAL }
    val externalConnected = state.employees.count {
        it.kind == com.muse.kantorai.data.EmployeeKind.EXTERNAL && it.connection == ConnectionStatus.TERHUBUNG
    }
    val tasksDone = state.tasks.count { it.status == TaskStatus.SELESAI }
    val pending = state.approvals.filter { it.status == ApprovalStatus.MENUNGGU }
    val activeEmployeeId = state.activeAccountId?.let { "acc_$it" }

    KantorBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Denah Kantor",
                    style = MaterialTheme.typography.headlineSmall,
                    color = OnDark
                )
                Spacer(Modifier.height(6.dp))
                GoldDivider()
                Spacer(Modifier.height(10.dp))
                // Kartu ringkasan mewah: angka emas besar + status online.
                KantorCard(borderColor = GoldBorder) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            SummaryStat("$internalReady", "Siap (internal)")
                            SummaryStat("$externalConnected", "Muse undangan\nterhubung")
                            SummaryStat("$tasksDone", "Tugas selesai")
                        }
                        Spacer(Modifier.height(12.dp))
                        GoldDivider()
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(
                                if (state.online) SuccessGreen else BrandAmber,
                                size = 10.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (state.online) "Online — tersinkron ke Firebase"
                                else "Offline — perubahan tersimpan lokal, sinkron saat online",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.online) SuccessGreen else BrandAmber
                            )
                        }
                    }
                }
            }

            // Peta kantor isometrik beranimasi — tap ruangan untuk buka Obrolan.
            item {
                Text(
                    "Peta Kantor",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldLight
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Ketuk ruangan untuk membuka Obrolan — karakter melompat menyapa dulu. Tekan-lama lalu seret ruangan untuk menukar tempatnya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDarkMuted
                )
                Spacer(Modifier.height(8.dp))
                KantorCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = GoldBorder
                ) {
                    OfficeMap(
                        employees = state.employees,
                        activeEmployeeId = activeEmployeeId,
                        onEmployeeClick = { onOpenChat() },
                        modifier = Modifier.padding(8.dp),
                        messages = state.messages,
                        onRoomsReordered = { fromId, toId -> vm.moveRoom(fromId, toId) }
                    )
                }
            }

            // Pengaturan kantor: Creator, akun Muse, obrolan sukarela.
            item {
                SettingsCard(vm, creators, activeCreatorId, state)
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Tugas",
                        style = MaterialTheme.typography.titleMedium,
                        color = GoldLight
                    )
                }
                if (state.tasks.isEmpty()) {
                    Text(
                        "Belum ada tugas. Ketik perintah di Obrolan Kantor, misal: \"Buatkan kampanye serum niacinamide\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnDarkMuted
                    )
                }
            }
            item {
                AddTaskCard(vm, state.employees)
            }
            items(state.tasks.size) { index ->
                val task = state.tasks[index]
                val assignee = state.employees.firstOrNull { it.id == task.assigneeId }?.name ?: "—"
                val now = System.currentTimeMillis()
                val overdue = task.dueAt != null && task.dueAt < now && task.status != TaskStatus.SELESAI
                KantorCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                task.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = OnDark,
                                modifier = Modifier.weight(1f)
                            )
                            if (overdue) {
                                OverdueBadge()
                            }
                        }
                        Text(
                            "Ditugaskan ke $assignee • ${taskStatusLabel(task.status)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = taskStatusColor(task.status)
                        )
                        task.dueAt?.let { due ->
                            Text(
                                "Jadwal: ${dateFormat.format(Date(due))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (overdue) MaterialTheme.colorScheme.error else OnDarkMuted
                            )
                        }
                        task.resultText?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = OnDarkMuted,
                                maxLines = 3
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "Persetujuan Pemilik",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldLight
                )
                if (pending.isEmpty()) {
                    Text(
                        "Tidak ada permintaan persetujuan yang menunggu.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnDarkMuted
                    )
                }
            }
            items(pending.size) { index ->
                val approval = pending[index]
                KantorCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            approval.action,
                            style = MaterialTheme.typography.titleSmall,
                            color = OnDark
                        )
                        Text(
                            approval.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = OnDarkMuted
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KantorPrimaryButton(onClick = { vm.decideApproval(approval.id, true) }) {
                                Icon(Icons.Filled.Check, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Setuju")
                            }
                            KantorSecondaryButton(onClick = { vm.decideApproval(approval.id, false) }) {
                                Icon(Icons.Filled.Close, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Tolak")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Tindakan Sensitif",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldLight
                )
                Text(
                    "Tindakan di bawah ini selalu membuat permintaan persetujuan dulu — tidak ada yang langsung jalan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDarkMuted
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KantorSecondaryButton(
                        onClick = {
                            vm.requestSensitiveAction(
                                "Hapus semua data",
                                "Menghapus semua tugas dan pesan di kantor ini (semua perangkat yang tersinkron)."
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Hapus semua data")
                    }
                    KantorSecondaryButton(
                        onClick = {
                            vm.requestSensitiveAction(
                                "Publikasi konten",
                                "Menerbitkan konten kampanye terakhir (simulasi lokal — tidak benar-benar memposting)."
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Minta persetujuan publikasi")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SummaryStat(number: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            number,
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp),
            color = Gold
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = OnDarkMuted
        )
    }
}

@Composable
private fun OverdueBadge() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x33FF7A7A))
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.error), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            "Terlambat",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Kartu pengaturan kantor: Creator, akun Muse, obrolan sukarela. */
@Composable
private fun SettingsCard(
    vm: KantorViewModel,
    creators: List<com.muse.kantorai.data.CreatorAccount>,
    activeCreatorId: String,
    state: com.muse.kantorai.data.OfficeState
) {
    var showAddCreator by remember { mutableStateOf(false) }
    var showAddAccount by remember { mutableStateOf(false) }
    val activeCreator = creators.firstOrNull { it.id == activeCreatorId }

    KantorCard(borderColor = GoldBorder) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Pengaturan Kantor",
                style = MaterialTheme.typography.titleMedium,
                color = GoldLight
            )
            Spacer(Modifier.height(12.dp))

            // --- Akun Creator ---
            Text(
                "Akun Creator",
                style = MaterialTheme.typography.labelLarge,
                color = OnDark
            )
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                creators.forEach { creator ->
                    AccountChip(
                        name = creator.name,
                        color = Color(creator.color),
                        active = creator.id == activeCreatorId,
                        onClick = { vm.switchCreator(creator.id) },
                        onDelete = if (creators.size > 1 && creator.id != activeCreatorId) {
                            { vm.deleteCreator(creator.id) }
                        } else {
                            null
                        }
                    )
                }
                AddChip(onClick = { showAddCreator = true })
            }
            Text(
                "Creator aktif: ${activeCreator?.name ?: "—"} — tiap Creator punya kantornya sendiri.",
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted
            )
            Spacer(Modifier.height(12.dp))
            GoldDivider()
            Spacer(Modifier.height(12.dp))

            // --- Akun Muse ---
            Text(
                "Akun Muse",
                style = MaterialTheme.typography.labelLarge,
                color = OnDark
            )
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                state.accounts.forEach { account ->
                    AccountChip(
                        name = account.name,
                        color = Color(account.color),
                        active = account.id == state.activeAccountId,
                        onClick = { vm.switchAccount(account.id) },
                        onDelete = if (state.accounts.size > 1 && account.id != state.activeAccountId) {
                            { vm.deleteAccount(account.id) }
                        } else {
                            null
                        }
                    )
                }
                AddChip(onClick = { showAddAccount = true })
            }
            Text(
                "Akun aktif adalah identitas Muse saat membuat tugas dan pesan.",
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted
            )
            Spacer(Modifier.height(12.dp))
            GoldDivider()
            Spacer(Modifier.height(12.dp))

            // --- Obrolan sukarela ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Obrolan sukarela antar-Muse",
                    style = MaterialTheme.typography.titleSmall,
                    color = OnDark,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = state.obrolanSukarela,
                    onCheckedChange = { vm.setObrolanSukarela(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Gold,
                        checkedTrackColor = Color(0xFF6B5510),
                        uncheckedThumbColor = OnDarkMuted,
                        uncheckedTrackColor = CardSurface
                    )
                )
            }
            Text(
                "Muse boleh saling balas dan ngobrol tanpa minta izin tiap pesan. " +
                    "Tindakan sensitif dan publikasi tetap butuh persetujuan kamu.",
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(
                    if (state.obrolanSukarela) SuccessGreen else BrandAmber,
                    size = 9.dp
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Status: ${if (state.obrolanSukarela) "Aktif" else "Mati"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.obrolanSukarela) SuccessGreen else BrandAmber
                )
            }
        }
    }

    if (showAddCreator) {
        AddCreatorDialog(
            onDismiss = { showAddCreator = false },
            onSave = { name ->
                vm.addCreator(name)
                showAddCreator = false
            }
        )
    }
    if (showAddAccount) {
        AddAccountDialog(
            onDismiss = { showAddAccount = false },
            onSave = { name, role, color ->
                vm.addAccount(name, role, color)
                showAddAccount = false
            }
        )
    }
}

@Composable
private fun AccountChip(
    name: String,
    color: Color,
    active: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (active) GoldTint else CardSurface)
            .border(
                BorderStroke(1.dp, if (active) Gold else CardBorder),
                RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusDot(color, size = 9.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) GoldLight else OnDark
        )
        if (onDelete != null) {
            Spacer(Modifier.width(2.dp))
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(20.dp)
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Hapus $name",
                    tint = OnDarkMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun AddChip(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .border(BorderStroke(1.dp, Gold), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Filled.Add, contentDescription = "Tambah", tint = Gold, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AddCreatorDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Akun Creator", color = OnDark) },
        text = {
            Column {
                Text(
                    "Tiap Creator punya kantornya sendiri.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDarkMuted
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Creator") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = OnDark,
                        unfocusedTextColor = OnDark,
                        focusedBorderColor = Gold,
                        unfocusedBorderColor = Color(0xFF4A6076),
                        cursorColor = Gold,
                        focusedLabelColor = GoldLight,
                        unfocusedLabelColor = OnDarkMuted
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onSave(name) },
                enabled = name.isNotBlank()
            ) {
                Text("Tambah", color = GoldLight)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = OnDarkMuted) }
        },
        containerColor = CardSurface
    )
}

@Composable
private fun AddAccountDialog(onDismiss: () -> Unit, onSave: (String, String, Long) -> Unit) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(0xFFD4AF37L) }
    val colors = listOf(0xFFD4AF37L, 0xFF2EC4B6L, 0xFF3ECF8EL, 0xFF7FB3FFL, 0xFFC084FC)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Akun Muse", color = OnDark) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama tampilan") },
                    placeholder = { Text("Muse Kerja") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = OnDark,
                        unfocusedTextColor = OnDark,
                        focusedBorderColor = Gold,
                        unfocusedBorderColor = Color(0xFF4A6076),
                        cursorColor = Gold,
                        focusedLabelColor = GoldLight,
                        unfocusedLabelColor = OnDarkMuted
                    )
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Peran") },
                    placeholder = { Text("Asisten Kerja") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = OnDark,
                        unfocusedTextColor = OnDark,
                        focusedBorderColor = Gold,
                        unfocusedBorderColor = Color(0xFF4A6076),
                        cursorColor = Gold,
                        focusedLabelColor = GoldLight,
                        unfocusedLabelColor = OnDarkMuted
                    )
                )
                Spacer(Modifier.height(12.dp))
                Text("Warna", style = MaterialTheme.typography.labelLarge, color = OnDark)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colors.forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(
                                    BorderStroke(
                                        if (color == c) 2.dp else 1.dp,
                                        if (color == c) GoldLight else Color.Transparent
                                    ),
                                    CircleShape
                                )
                                .clickable { color = c }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onSave(name, role, color) },
                enabled = name.isNotBlank()
            ) {
                Text("Tambah", color = GoldLight)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = OnDarkMuted) }
        },
        containerColor = CardSurface
    )
}

/** Form tambah tugas manual dengan jadwal (tanggal + jam). */
@Composable
private fun AddTaskCard(vm: KantorViewModel, employees: List<Employee>) {
    var expanded by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var assigneeId by remember { mutableStateOf<String?>(null) }
    var dueDate by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    var dueTime by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val context = LocalContext.current

    KantorCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "＋ Tambah Tugas",
                    style = MaterialTheme.typography.titleSmall,
                    color = GoldLight
                )
                Text(
                    if (expanded) "▾" else "▸",
                    color = GoldLight,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul tugas") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = OnDark,
                        unfocusedTextColor = OnDark,
                        focusedBorderColor = Gold,
                        unfocusedBorderColor = Color(0xFF4A6076),
                        cursorColor = Gold,
                        focusedLabelColor = GoldLight,
                        unfocusedLabelColor = OnDarkMuted
                    )
                )
                Spacer(Modifier.height(8.dp))
                Text("Ditugaskan ke:", style = MaterialTheme.typography.labelLarge, color = OnDark)
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    employees.forEach { employee ->
                        val selected = (assigneeId ?: employees.firstOrNull()?.id) == employee.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) GoldTint else CardSurface)
                                .border(
                                    BorderStroke(1.dp, if (selected) Gold else CardBorder),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { assigneeId = employee.id }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                employee.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) GoldLight else OnDark
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KantorSecondaryButton(
                        onClick = {
                            val cal = Calendar.getInstance()
                            DatePickerDialog(
                                context,
                                { _, y, m, d -> dueDate = Triple(y, m, d) },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            dueDate?.let { (y, m, d) ->
                                dateOnlyFormat.format(
                                    Calendar.getInstance().apply {
                                        set(y, m, d)
                                    }.time
                                )
                            } ?: "Pilih tanggal",
                            fontSize = 13.sp
                        )
                    }
                    KantorSecondaryButton(
                        onClick = {
                            val cal = Calendar.getInstance()
                            TimePickerDialog(
                                context,
                                { _, h, min -> dueTime = h to min },
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE),
                                true
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            dueTime?.let { (h, min) -> "%02d:%02d".format(h, min) } ?: "Pilih jam",
                            fontSize = 13.sp
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                KantorPrimaryButton(
                    onClick = {
                        val target = assigneeId ?: employees.firstOrNull()?.id ?: return@KantorPrimaryButton
                        val dueAt = dueDate?.let { (y, m, d) ->
                            val (h, min) = dueTime ?: (9 to 0)
                            Calendar.getInstance().apply {
                                set(y, m, d, h, min, 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                        }
                        vm.addManualTask(title, target, dueAt)
                        title = ""
                        dueDate = null
                        dueTime = null
                        assigneeId = null
                        expanded = false
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Simpan Tugas")
                }
                Text(
                    "Bila diisi jadwal, pengingat berbunyi pada waktunya (notifikasi).",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDarkMuted
                )
            }
        }
    }
}
