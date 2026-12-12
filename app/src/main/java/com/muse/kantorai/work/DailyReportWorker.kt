package com.muse.kantorai.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.muse.kantorai.data.CreatorStore
import com.muse.kantorai.data.DailyReportBuilder
import com.muse.kantorai.data.LocalStore
import com.muse.kantorai.notifications.NotificationHelper

/**
 * Laporan harian otomatis (dijadwalkan berkala jam 08:00 dari KantorApp).
 * Dibuat lokal dari data kantor hari itu (kantor Creator aktif), disimpan
 * supaya bisa dibaca lagi di layar Laporan, dan dikirim sebagai satu
 * notifikasi ringkasan.
 */
class DailyReportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val creatorId = CreatorStore(applicationContext).activeCreatorId()
            val store = LocalStore(applicationContext, creatorId)
            val state = store.loadState() ?: return Result.success()
            val report = DailyReportBuilder.build(state)
            store.saveReport(report)
            NotificationHelper.show(
                applicationContext,
                "Laporan harian Kantor Muse",
                "Selesai hari ini: ${report.doneCount} tugas • Masih berjalan: ${report.inProgressCount} • Terlambat: ${report.overdueCount}",
                NotificationHelper.TARGET_REPORT,
                ("daily_${report.date}").hashCode()
            )
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
