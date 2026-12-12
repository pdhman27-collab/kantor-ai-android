package com.muse.kantorai.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.muse.kantorai.MainActivity
import com.muse.kantorai.R

/**
 * Notifikasi sistem Kantor Muse.
 *
 * Channel "Kantor Muse" dibuat sekali di KantorApp. Notifikasi dipakai
 * untuk: tugas selesai, balasan baru di chat, pengingat jadwal tugas,
 * dan ringkasan laporan harian. Satu notifikasi per peristiwa (ID unik
 * per pesan/tugas) supaya tidak spam. Tap notifikasi membuka layar yang
 * relevan (Denah Kantor / Obrolan / Laporan) lewat extra "target".
 * Tidak ada notifikasi untuk aktivitas perangkat sendiri — pemanggil
 * (KantorRepository) sudah menyaringnya sebelum memanggil ke sini.
 */
object NotificationHelper {

    const val CHANNEL_ID = "kantor_muse"
    const val TARGET_OFFICE = "office"
    const val TARGET_CHAT = "chat"
    const val TARGET_REPORT = "report"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Kantor Muse",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Tugas selesai, balasan chat, pengingat jadwal, dan laporan harian."
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    fun show(context: Context, title: String, body: String, target: String, id: Int) {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("target", target)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(id, notification)
    }
}
