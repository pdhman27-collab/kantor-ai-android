package com.muse.kantorai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.BuildConfig
import com.muse.kantorai.data.ConnectionStatus
import com.muse.kantorai.data.Employee
import com.muse.kantorai.data.EmployeeKind
import com.muse.kantorai.data.TaskStatus
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.theme.EmployeeAvatar
import com.muse.kantorai.ui.theme.Gold
import com.muse.kantorai.ui.theme.GoldBorder
import com.muse.kantorai.ui.theme.GoldDivider
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.GoldTint
import com.muse.kantorai.ui.theme.KantorBackground
import com.muse.kantorai.ui.theme.KantorCard
import com.muse.kantorai.ui.theme.KantorPrimaryButton
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted
import com.muse.kantorai.ui.theme.StatusDot
import com.muse.kantorai.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Daftar karyawan: internal, agen kustom, dan Muse eksternal (undangan). */
@Composable
fun EmployeesScreen(vm: KantorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val internal = state.employees.filter { it.kind == EmployeeKind.INTERNAL }
    val external = state.employees.filter { it.kind == EmployeeKind.EXTERNAL }
    var showWizard by remember { mutableStateOf(false) }
    var editSkillsFor by remember { mutableStateOf<Employee?>(null) }

    KantorBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Karyawan",
                        style = MaterialTheme.typography.headlineSmall,
                        color = OnDark
                    )
                    KantorPrimaryButton(onClick = { showWizard = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah Agen")
                    }
                }
            }
            item {
                Text(
                    "Karyawan Internal",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldLight
                )
            }
            items(internal.size) { index ->
                EmployeeDetailCard(
                    employee = internal[index],
                    state = state,
                    onRevoke = null,
                    onEditSkills = { editSkillsFor = internal[index] },
                    onDeleteCustom = if (internal[index].id.startsWith("agent_")) {
                        { vm.deleteCustomAgent(internal[index].id) }
                    } else {
                        null
                    },
                    onChangeLimit = { limit ->
                        vm.updateDailyLimit(internal[index].id, limit)
                    }
                )
            }
            item {
                Text(
                    "Muse Eksternal (Undangan)",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldLight
                )
                if (external.isEmpty()) {
                    Text(
                        "Belum ada Muse eksternal yang bergabung. Buat kode undangan di tab Undangan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnDarkMuted
                    )
                }
            }
            items(external.size) { index ->
                val employee = external[index]
                EmployeeDetailCard(
                    employee = employee,
                    state = state,
                    onRevoke = { vm.revokeExternal(employee.id) },
                    onEditSkills = null,
                    onDeleteCustom = null,
                    onChangeLimit = null
                )
            }
            item {
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showWizard) {
        AddAgentWizard(
            onDismiss = { showWizard = false },
            onDone = { name, role, skills ->
                vm.addCustomAgent(name, role, skills)
                showWizard = false
            }
        )
    }

    editSkillsFor?.let { employee ->
        EditSkillsDialog(
            employee = employee,
            onDismiss = { editSkillsFor = null },
            onSave = { skills ->
                vm.updateEmployeeSkills(employee.id, skills)
                editSkillsFor = null
            }
        )
    }
}

/** Kartu detail karyawan: profil, skill, status, kuota, info sistem. */
@Composable
fun EmployeeDetailCard(
    employee: Employee,
    state: com.muse.kantorai.data.OfficeState,
    onRevoke: (() -> Unit)?,
    onEditSkills: (() -> Unit)?,
    onDeleteCustom: (() -> Unit)?,
    onChangeLimit: ((Int) -> Unit)?
) {
    val now = System.currentTimeMillis()
    val dayStart = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val doneToday = state.tasks.count {
        it.assigneeId == employee.id && it.status == TaskStatus.SELESAI &&
            (it.completedAt ?: it.createdAt) >= dayStart
    }
    val connectionColor = when (employee.connection) {
        ConnectionStatus.TERHUBUNG -> SuccessGreen
        ConnectionStatus.SIAP_INTERNAL -> com.muse.kantorai.ui.theme.BrandTeal
        ConnectionStatus.OFFLINE -> OnDarkMuted
    }
    val isActiveAccount = employee.id == state.activeAccountId?.let { "acc_$it" }

    KantorCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (isActiveAccount) GoldBorder else com.muse.kantorai.ui.theme.CardBorder
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EmployeeAvatar(employee.name, size = 52.dp, employeeId = employee.id)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        employee.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = GoldLight,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        employee.role,
                        style = MaterialTheme.typography.bodySmall,
                        color = OnDarkMuted
                    )
                    if (isActiveAccount) {
                        Text(
                            "Akun Muse aktif",
                            style = MaterialTheme.typography.labelSmall,
                            color = Gold
                        )
                    }
                }
                if (onEditSkills != null) {
                    IconButton(onClick = onEditSkills) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit skill", tint = GoldLight)
                    }
                }
                if (onDeleteCustom != null) {
                    IconButton(onClick = onDeleteCustom) {
                        Icon(Icons.Filled.Delete, contentDescription = "Hapus agen", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            GoldDivider()
            Spacer(Modifier.height(10.dp))

            // Skill
            Text(
                "Skill",
                style = MaterialTheme.typography.labelLarge,
                color = OnDark
            )
            Spacer(Modifier.height(4.dp))
            if (employee.skills.isEmpty()) {
                Text(
                    "Belum ada skill — ketuk ikon edit untuk menambahkan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDarkMuted
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    employee.skills.take(4).forEach { skill ->
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .background(GoldTint, RoundedCornerShape(12.dp))
                                .border(BorderStroke(1.dp, GoldBorder), RoundedCornerShape(12.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                skill,
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldLight
                            )
                        }
                    }
                    if (employee.skills.size > 4) {
                        Text(
                            "+${employee.skills.size - 4}",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnDarkMuted
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            DetailRow("Jenis", if (employee.kind == EmployeeKind.INTERNAL) "Internal" else "Eksternal (undangan)")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Koneksi: ", style = MaterialTheme.typography.bodySmall, color = OnDarkMuted)
                StatusDot(connectionColor, size = 8.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    connectionLabel(employee),
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDark
                )
            }
            DetailRow(
                "Keamanan",
                if (employee.securityOk) "Aman" else "Perlu perhatian",
                valueColor = if (employee.securityOk) SuccessGreen else MaterialTheme.colorScheme.error
            )
            DetailRow("Status kerja", workLabel(employee.workStatus))
            employee.currentTask?.let {
                DetailRow("Tugas", it)
            }

            // Kuota harian (hanya untuk karyawan internal).
            if (employee.kind == EmployeeKind.INTERNAL && onChangeLimit != null) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Kuota: $doneToday/${employee.dailyLimit} tugas hari ini",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnDark
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { onChangeLimit(employee.dailyLimit - 1) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Text("−", color = GoldLight, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "${employee.dailyLimit}",
                        style = MaterialTheme.typography.titleSmall,
                        color = GoldLight
                    )
                    IconButton(
                        onClick = { onChangeLimit(employee.dailyLimit + 1) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Text("+", color = GoldLight, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            // Info sistem.
            Spacer(Modifier.height(8.dp))
            GoldDivider()
            Spacer(Modifier.height(8.dp))
            DetailRow(
                "Terakhir aktif",
                employee.lastSeenAt?.let {
                    SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")).format(Date(it))
                } ?: if (employee.kind == EmployeeKind.INTERNAL) "Selalu siap (internal)" else "—"
            )
            DetailRow(
                "Koneksi kantor",
                if (state.online) "Online — tersinkron ke Firebase" else "Offline — data lokal"
            )
            DetailRow("Versi aplikasi", "Kantor Muse ${BuildConfig.VERSION_NAME}")

            if (onRevoke != null && employee.connection == ConnectionStatus.TERHUBUNG) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onRevoke,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Gold),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldLight)
                ) {
                    Text("Cabut akses")
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color = OnDark) {
    Row(modifier = Modifier.padding(vertical = 1.dp)) {
        Text("$label: ", style = MaterialTheme.typography.bodySmall, color = OnDarkMuted)
        Text(value, style = MaterialTheme.typography.bodySmall, color = valueColor)
    }
}

/**
 * Wizard tambah agen — 4 langkah: Nama → Peran → Skill → Ringkasan.
 * Agen baru dibuat sebagai karyawan kantor dan disinkron ke Firestore.
 */
@Composable
private fun AddAgentWizard(
    onDismiss: () -> Unit,
    onDone: (String, String, List<String>) -> Unit
) {
    var step by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var skillsText by remember { mutableStateOf("") }
    val skills = skillsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val titles = listOf("Nama Agen", "Peran", "Skill", "Ringkasan")
    val canNext = when (step) {
        0 -> name.isNotBlank()
        1 -> role.isNotBlank()
        else -> true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Tambah Agen Baru", color = OnDark)
                Text(
                    "Langkah ${step + 1} dari 4 — ${titles[step]}",
                    style = MaterialTheme.typography.bodySmall,
                    color = GoldLight
                )
            }
        },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { i ->
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .background(
                                    if (i <= step) Gold else Color(0xFF3A4A5E),
                                    RoundedCornerShape(2.dp)
                                )
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                when (step) {
                    0 -> OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama agen") },
                        placeholder = { Text("mis. Hana") },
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
                    1 -> OutlinedTextField(
                        value = role,
                        onValueChange = { role = it },
                        label = { Text("Peran") },
                        placeholder = { Text("mis. Riset Pasar") },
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
                    2 -> {
                        OutlinedTextField(
                            value = skillsText,
                            onValueChange = { skillsText = it },
                            label = { Text("Skill (pisahkan dengan koma)") },
                            placeholder = { Text("mis. riset, menulis, analisis") },
                            singleLine = false,
                            maxLines = 3,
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
                        if (skills.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Skill: ${skills.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = GoldLight
                            )
                        }
                    }
                    3 -> {
                        Text("Nama: $name", style = MaterialTheme.typography.bodyMedium, color = OnDark)
                        Text("Peran: $role", style = MaterialTheme.typography.bodyMedium, color = OnDark)
                        Text(
                            "Skill: ${if (skills.isEmpty()) "—" else skills.joinToString(", ")}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnDark
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Agen akan muncul di Denah Kantor dan daftar karyawan, lalu disinkron ke semua perangkat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnDarkMuted
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (step < 3) {
                TextButton(onClick = { step++ }, enabled = canNext) {
                    Text("Lanjut", color = GoldLight)
                }
            } else {
                TextButton(onClick = { onDone(name, role, skills) }) {
                    Text("Buat Agen", color = GoldLight)
                }
            }
        },
        dismissButton = {
            if (step > 0) {
                TextButton(onClick = { step-- }) { Text("Kembali", color = OnDarkMuted) }
            } else {
                TextButton(onClick = onDismiss) { Text("Batal", color = OnDarkMuted) }
            }
        },
        containerColor = com.muse.kantorai.ui.theme.CardSurface
    )
}

/** Dialog edit skill karyawan (daftar dipisah koma). */
@Composable
private fun EditSkillsDialog(
    employee: Employee,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    var text by remember { mutableStateOf(employee.skills.joinToString(", ")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Skill — ${employee.name}", color = OnDark) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Skill (pisahkan dengan koma)") },
                singleLine = false,
                maxLines = 4,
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
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(text.split(",").map { it.trim() }.filter { it.isNotEmpty() })
            }) {
                Text("Simpan", color = GoldLight)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = OnDarkMuted) }
        },
        containerColor = com.muse.kantorai.ui.theme.CardSurface
    )
}
