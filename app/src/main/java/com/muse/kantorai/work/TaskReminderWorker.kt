package com.muse.kantorai.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.muse.kantorai.data.CreatorStore
import com.muse.kantorai.data.LocalStore
import com.muse.kantorai.data.TaskStatus
import com.muse.kantorai.notifications.NotificationHelper

/**
 * Pengingat jadwal tugas: dijadwalkan sekali saat tugas dibuat (lihat
 * KantorRepository.scheduleReminder). Saat berjalan, cek apakah tugas
 * masih ada dan belum selesai — kalau sudah selesai, diam saja.
 * Jalan dari data lokal, tanpa internet. Membaca kantor Creator aktif.
 */
class TaskReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getString("taskId") ?: return Result.failure()
        val title = inputData.getString("title") ?: "Tugas"
        return try {
            val creatorId = CreatorStore(applicationContext).activeCreatorId()
            val state = LocalStore(applicationContext, creatorId).loadState()
            val task = state?.tasks?.firstOrNull { it.id == taskId }
            if (task != null && task.status != TaskStatus.SELESAI) {
                NotificationHelper.show(
                    applicationContext,
                    "Pengingat tugas",
                    "Waktunya mengerjakan: $title",
                    NotificationHelper.TARGET_OFFICE,
                    ("reminder_$taskId").hashCode()
                )
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
