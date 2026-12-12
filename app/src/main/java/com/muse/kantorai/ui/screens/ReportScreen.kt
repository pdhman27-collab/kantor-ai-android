package com.muse.kantorai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.data.DailyReport
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.theme.GoldBorder
import com.muse.kantorai.ui.theme.GoldDivider
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.KantorBackground
import com.muse.kantorai.ui.theme.KantorCard
import com.muse.kantorai.ui.theme.KantorPrimaryButton
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Laporan Harian: ringkasan otomatis yang dibuat setiap hari jam 08:00
 * (WorkManager) dari data kantor lokal, plus tombol buat laporan hari
 * ini secara manual. Laporan tersimpan dan bisa dibaca lagi.
 */
@Composable
fun ReportScreen(vm: KantorViewModel) {
    val reports by vm.reports.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf<String?>(null) }

    KantorBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Laporan Harian",
                    style = MaterialTheme.typography.headlineSmall,
                    color = OnDark
                )
                Spacer(Modifier.height(6.dp))
                GoldDivider()
                Spacer(Modifier.height(10.dp))
                Text(
                    "Ringkasan otomatis dibuat setiap hari jam 08:00 dari data kantor: " +
                        "tugas selesai, tugas berjalan, siapa mengerjakan apa, dan pesan penting.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnDarkMuted
                )
                Spacer(Modifier.height(12.dp))
                KantorPrimaryButton(
                    onClick = { vm.generateDailyReport() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Buat Laporan Hari Ini")
                }
            }
            if (reports.isEmpty()) {
                item {
                    Text(
                        "Belum ada laporan. Laporan pertama dibuat otomatis besok jam 08:00, " +
                            "atau ketuk tombol di atas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnDarkMuted
                    )
                }
            }
            items(reports) { report ->
                ReportCard(
                    report = report,
                    expanded = expanded == report.date,
                    onToggle = {
                        expanded = if (expanded == report.date) null else report.date
                    }
                )
            }
            item {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ReportCard(report: DailyReport, expanded: Boolean, onToggle: () -> Unit) {
    val dateLabel = try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(report.date)
        SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID")).format(parsed ?: Date())
    } catch (_: Exception) {
        report.date
    }
    KantorCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = GoldBorder
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    dateLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = GoldLight
                )
                Text(
                    if (expanded) "▾" else "▸",
                    color = GoldLight,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Selesai: ${report.doneCount}  •  Berjalan: ${report.inProgressCount}  •  " +
                    "Terlambat: ${report.overdueCount}  •  Pesan: ${report.messageCount}",
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted
            )
            if (expanded) {
                Spacer(Modifier.height(10.dp))
                GoldDivider()
                Spacer(Modifier.height(10.dp))
                Text(
                    report.summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnDark
                )
            }
            // Ketuk tombol di bawah untuk buka/tutup detail laporan.
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.TextButton(onClick = onToggle) {
                Text(
                    if (expanded) "Tutup detail" else "Lihat detail",
                    color = GoldLight
                )
            }
        }
    }
}
