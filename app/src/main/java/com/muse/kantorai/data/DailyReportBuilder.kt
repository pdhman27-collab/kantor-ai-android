package com.muse.kantorai.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Penyusun laporan harian — dipakai oleh repository (tombol manual) dan
 * oleh DailyReportWorker (otomatis jam 08:00). Murni fungsi atas
 * [OfficeState], tanpa akses jaringan: laporan jalan dari data lokal.
 */
object DailyReportBuilder {

    fun build(state: OfficeState, now: Long = System.currentTimeMillis()): DailyReport {
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
        val dayStart = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val doneToday = state.tasks.filter { task ->
            task.status == TaskStatus.SELESAI &&
                (task.completedAt ?: task.createdAt) >= dayStart
        }
        val active = state.tasks.filter {
            it.status == TaskStatus.LAGI_KERJA || it.status == TaskStatus.MENUNGGU
        }
        val overdue = state.tasks.filter {
            it.dueAt != null && it.dueAt < now && it.status != TaskStatus.SELESAI
        }
        val messagesToday = state.messages.filter { it.timestamp >= dayStart }
        val assignees = active.groupBy { task ->
            state.employees.firstOrNull { it.id == task.assigneeId }?.name ?: "—"
        }

        val dateLabel = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID")).format(Date(now))
        val lines = StringBuilder()
        lines.append("Laporan harian $dateLabel\n\n")
        lines.append("Tugas selesai hari ini: ${doneToday.size}\n")
        doneToday.take(5).forEach { lines.append("• ${it.title}\n") }
        if (doneToday.size > 5) lines.append("• ... dan ${doneToday.size - 5} lagi\n")
        lines.append("\nTugas masih berjalan: ${active.size}\n")
        assignees.forEach { (name, tasks) ->
            lines.append("• $name: ${tasks.joinToString(", ") { it.title }}\n")
        }
        if (overdue.isNotEmpty()) {
            lines.append("\nTerlambat: ${overdue.size}\n")
            overdue.take(5).forEach { lines.append("• ${it.title}\n") }
        }
        lines.append("\nPesan hari ini: ${messagesToday.size} pesan")
        val important = state.messages
            .filter { it.timestamp >= dayStart && it.isSystem }
            .takeLast(2)
        important.forEach { lines.append("\n• ${it.text}") }

        return DailyReport(
            date = dateKey,
            createdAt = now,
            doneCount = doneToday.size,
            inProgressCount = active.size,
            overdueCount = overdue.size,
            messageCount = messagesToday.size,
            doneTitles = doneToday.map { it.title },
            activeTitles = active.map { it.title },
            summaryText = lines.toString().trimEnd()
        )
    }
}
