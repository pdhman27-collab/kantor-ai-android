package com.muse.kantorai.data

import android.content.Context
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Penyimpanan lokal di perangkat (cache + fallback offline):
 * - SharedPreferences untuk status aktivasi kantor dan ID presence yang
 *   di-heartbeat perangkat ini.
 * - Satu file JSON (kantor_state.json) di penyimpanan internal untuk
 *   karyawan, tugas, pesan, undangan, dan persetujuan.
 * Sejak v1.1.0, data yang sama juga disinkron ke Firestore sebagai
 * server bersama (lihat FirestoreSync) — file JSON ini tetap dipakai
 * sebagai cache saat offline dan saat pertama dibuka.
 */
class LocalStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("kantor_ai_prefs", Context.MODE_PRIVATE)
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val stateFile: File = File(appContext.filesDir, "kantor_state.json")

    fun isActivated(): Boolean = prefs.getBoolean("activated", false)

    fun setActivated(value: Boolean) {
        prefs.edit().putBoolean("activated", value).apply()
    }

    /**
     * ID Muse eksternal yang heartbeat-nya ditulis perangkat INI.
     * Hanya Muse yang bergabung lewat perangkat ini yang di-heartbeat di
     * sini — Muse yang bergabung dari perangkat lain di-heartbeat oleh
     * perangkatnya sendiri. Kalau tidak dibatasi begini, perangkat pemilik
     * akan membuat semua Muse eksternal terlihat "Terhubung" selamanya.
     */
    fun trackedPresenceIds(): Set<String> =
        prefs.getStringSet("presence_tracked", emptySet()) ?: emptySet()

    fun setTrackedPresenceIds(ids: Set<String>) {
        prefs.edit().putStringSet("presence_tracked", ids.toSet()).apply()
    }

    suspend fun loadState(): OfficeState? = withContext(Dispatchers.IO) {
        try {
            if (!stateFile.exists()) return@withContext null
            gson.fromJson(stateFile.readText(), OfficeState::class.java)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveState(state: OfficeState) = withContext(Dispatchers.IO) {
        try {
            stateFile.writeText(gson.toJson(state))
        } catch (_: Exception) {
            // Penyimpanan gagal: state di memori tetap jalan; tidak ada crash.
        }
    }

    fun stateFileExists(): Boolean = stateFile.exists()

    fun readRawState(): String? = try {
        if (stateFile.exists()) stateFile.readText() else null
    } catch (_: Exception) {
        null
    }
}
