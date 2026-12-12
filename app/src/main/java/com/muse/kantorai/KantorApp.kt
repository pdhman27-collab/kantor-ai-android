package com.muse.kantorai

import android.app.Application
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings

/**
 * Application Kantor Muse.
 *
 * Satu-satunya yang dilakukan di sini: mengaktifkan persistence Firestore
 * SEBELUM ada pemakaian Firestore apa pun (aturan Firebase: pengaturan
 * harus dipasang sebelum instance dipakai pertama kali).
 *
 * Persistence membuat aplikasi tetap bisa dipakai tanpa internet:
 * baca/tulis dilayani dari cache lokal, lalu sinkron otomatis ke server
 * saat internet kembali.
 */
class KantorApp : Application() {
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
    }
}
