package com.muse.kantorai

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.muse.kantorai.notifications.NotificationHelper
import com.muse.kantorai.work.DailyReportWorker
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Application Kantor Muse.
 *
 * - Mengaktifkan persistence Firestore SEBELUM ada pemakaian Firestore
 *   apa pun (aturan Firebase: pengaturan harus dipasang sebelum instance
 *   dipakai pertama kali). Persistence membuat aplikasi tetap bisa
 *   dipakai tanpa internet: baca/tulis dilayani dari cache lokal, lalu
 *   sinkron otomatis ke server saat internet kembali.
 * - Membuat channel notifikasi "Kantor Muse" sekali.
 * - Melacak apakah aplikasi sedang di foreground (dipakai repository
 *   supaya notifikasi hanya muncul saat aplikasi di latar belakang).
 * - Menjadwalkan laporan harian otomatis jam 08:00 (WorkManager berkala).
 */
class KantorApp : Application() {

    companion object {
        /** True bila ada activity aplikasi yang sedang terlihat. */
        @Volatile
        var isAppForeground: Boolean = false
            private set
    }

    private var resumedActivities = 0

    private val lifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            resumedActivities++
            isAppForeground = true
        }

        override fun onActivityPaused(activity: Activity) {
            resumedActivities = (resumedActivities - 1).coerceAtLeast(0)
            if (resumedActivities == 0) isAppForeground = false
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
        override fun onActivityStarted(activity: Activity) {}
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    }

    override fun onCreate() {
        super.onCreate()
        try {
            FirebaseFirestore.getInstance().firestoreSettings = firestoreSettings {
                isPersistenceEnabled = true
            }
        } catch (_: Exception) {
            // Pengaturan sudah dipasang (mis. proses dibuat ulang):
            // lanjut saja, persistence tetap aktif dari pemasangan pertama.
        }
        NotificationHelper.createChannel(this)
        registerActivityLifecycleCallbacks(lifecycleCallbacks)
        scheduleDailyReport()
    }

    /** Laporan harian berkala setiap 24 jam, pertama kali jam 08:00 pagi. */
    private fun scheduleDailyReport() {
        val now = Calendar.getInstance()
        val nextEight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        val initialDelay = nextEight.timeInMillis - now.timeInMillis
        val request = PeriodicWorkRequestBuilder<DailyReportWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
            .addTag("daily_report")
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "daily_report",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
