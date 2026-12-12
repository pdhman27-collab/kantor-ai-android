package com.muse.kantorai.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.data.ApprovalStatus
import com.muse.kantorai.data.ConnectionStatus
import com.muse.kantorai.data.Employee
import com.muse.kantorai.data.EmployeeKind
import com.muse.kantorai.data.TaskStatus
import com.muse.kantorai.data.WorkStatus
import com.muse.kantorai.ui.KantorViewModel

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

/** Denah Kantor: ringkasan, kartu karyawan, tugas, persetujuan, tindakan sensitif. */
@Composable
fun OfficeScreen(vm: KantorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val internalReady = state.employees.count { it.kind == EmployeeKind.INTERNAL }
    val externalConnected = state.employees.count {
        it.kind == EmployeeKind.EXTERNAL && it.connection == ConnectionStatus.TERHUBUNG
    }
    val tasksDone = state.tasks.count { it.status == TaskStatus.SELESAI }
    val pending = state.approvals.filter { it.status == ApprovalStatus.MENUNGGU }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Denah Kantor", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "$internalReady siap (internal)  •  $externalConnected Muse undangan terhubung  •  $tasksDone tugas selesai",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                if (state.online) "● Online — tersinkron ke Firebase"
                else "○ Offline — perubahan tersimpan lokal, sinkron saat online",
                style = MaterialTheme.typography.bodySmall
            )
        }

        state.employees.chunked(2).forEach { row ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { employee -> EmployeeCard(employee, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        item {
            Text("Tugas", style = MaterialTheme.typography.titleMedium)
            if (state.tasks.isEmpty()) {
                Text(
                    "Belum ada tugas. Ketik perintah di Obrolan Kantor, misal: \"Buatkan kampanye serum niacinamide\".",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        items(state.tasks.size) { index ->
            val task = state.tasks[index]
            val assignee = state.employees.firstOrNull { it.id == task.assigneeId }?.name ?: "—"
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(task.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Ditugaskan ke $assignee • ${taskStatusLabel(task.status)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    task.resultText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                    }
                }
            }
        }

        item {
            Text("Persetujuan Pemilik", style = MaterialTheme.typography.titleMedium)
            if (pending.isEmpty()) {
                Text(
                    "Tidak ada permintaan persetujuan yang menunggu.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        items(pending.size) { index ->
            val approval = pending[index]
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(approval.action, style = MaterialTheme.typography.titleSmall)
                    Text(approval.detail, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.decideApproval(approval.id, true) }) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Setuju")
                        }
                        OutlinedButton(onClick = { vm.decideApproval(approval.id, false) }) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Tolak")
                        }
                    }
                }
            }
        }

        item {
            Text("Tindakan Sensitif", style = MaterialTheme.typography.titleMedium)
            Text(
                "Tindakan di bawah ini selalu membuat permintaan persetujuan dulu — tidak ada yang langsung jalan.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        vm.requestSensitiveAction(
                            "Hapus semua data",
                            "Menghapus semua tugas dan pesan di kantor ini (semua perangkat yang tersinkron)."
                        )
                    }
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Hapus semua data")
                }
                OutlinedButton(
                    onClick = {
                        vm.requestSensitiveAction(
                            "Publikasi konten",
                            "Menerbitkan konten kampanye terakhir (simulasi lokal — tidak benar-benar memposting)."
                        )
                    }
                ) {
                    Text("Minta persetujuan publikasi")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun EmployeeCard(employee: Employee, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(employee.name, style = MaterialTheme.typography.titleMedium)
            Text(employee.role, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            Text(
                connectionLabel(employee),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(workLabel(employee.workStatus), style = MaterialTheme.typography.bodySmall)
            employee.currentTask?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (employee.securityOk) "Aman" else "Perlu perhatian",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
