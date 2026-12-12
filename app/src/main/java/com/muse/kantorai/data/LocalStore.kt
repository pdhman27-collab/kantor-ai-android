package com.muse.kantorai.data

import android.content.Context
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Penyimpanan lokal di perangkat:
 * - SharedPreferences untuk status aktivasi kantor.
 * - Satu file JSON (kantor_state.json) di penyimpanan internal untuk
 *   karyawan, tugas, pesan, undangan, dan persetujuan.
 * Tidak ada server, tidak ada URL eksternal, tidak ada internet.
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
