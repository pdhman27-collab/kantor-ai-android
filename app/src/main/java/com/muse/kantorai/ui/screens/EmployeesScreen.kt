package com.muse.kantorai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.data.ConnectionStatus
import com.muse.kantorai.data.Employee
import com.muse.kantorai.data.EmployeeKind
import com.muse.kantorai.ui.KantorViewModel

/** Daftar karyawan: internal dan Muse eksternal yang bergabung lewat undangan. */
@Composable
fun EmployeesScreen(vm: KantorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val internal = state.employees.filter { it.kind == EmployeeKind.INTERNAL }
    val external = state.employees.filter { it.kind == EmployeeKind.EXTERNAL }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Karyawan", style = MaterialTheme.typography.headlineSmall)
        }
        item {
            Text("Karyawan Internal", style = MaterialTheme.typography.titleMedium)
        }
        items(internal.size) { index ->
            EmployeeDetailCard(internal[index], onRevoke = null)
        }
        item {
            Text("Muse Eksternal (Undangan)", style = MaterialTheme.typography.titleMedium)
            if (external.isEmpty()) {
                Text(
                    "Belum ada Muse eksternal yang bergabung. Buat kode undangan di tab Undangan.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        items(external.size) { index ->
            val employee = external[index]
            EmployeeDetailCard(employee, onRevoke = { vm.revokeExternal(employee.id) })
        }
        item {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun EmployeeDetailCard(employee: Employee, onRevoke: (() -> Unit)?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "${employee.name} — ${employee.role}",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                "Jenis: ${if (employee.kind == EmployeeKind.INTERNAL) "Internal" else "Eksternal (undangan)"}",
                style = MaterialTheme.typography.bodySmall
            )
            Text("Koneksi: ${connectionLabel(employee)}", style = MaterialTheme.typography.bodySmall)
            Text(
                "Keamanan: ${if (employee.securityOk) "Aman" else "Perlu perhatian"}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Status kerja: ${workLabel(employee.workStatus)}",
                style = MaterialTheme.typography.bodySmall
            )
            employee.currentTask?.let {
                Text("Tugas: $it", style = MaterialTheme.typography.bodySmall)
            }
            if (onRevoke != null && employee.connection == ConnectionStatus.TERHUBUNG) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onRevoke) {
                    Text("Cabut akses")
                }
            }
        }
    }
}
