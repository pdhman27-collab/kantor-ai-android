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
 * - Satu file JSON per Creator (kantor_state.json untuk Creator default,
 *   kantor_state_<id>.json untuk Creator lain) untuk karyawan, tugas,
 *   pesan, undangan, dan persetujuan.
 * Sejak v1.1.0, data yang sama juga disinkron ke Firestore sebagai
 * server bersama (lihat FirestoreSync) — file JSON ini tetap dipakai
 * sebagai cache saat offline dan saat pertama dibuka.
 */
class LocalStore(context: Context, creatorId: String = "utama") {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("kantor_ai_prefs", Context.MODE_PRIVATE)
    private val gson = GsonBuilder().setPrettyPrinting().create()

    /** Akhiran kosong untuk Creator default (kompatibel dengan data lama). */
    private val suffix = if (creatorId == "utama") "" else "_$creatorId"
    private val stateFile: File = File(appContext.filesDir, "kantor_state$suffix.json")

    fun isActivated(): Boolean = prefs.getBoolean("activated$suffix", false)

    fun setActivated(value: Boolean) {
        prefs.edit().putBoolean("activated$suffix", value).apply()
    }

    /**
     * Flag PERANGKAT (bukan per Creator — kuncinya tanpa akhiran):
     * pemilik perangkat ini sudah menyiapkan kantornya sendiri (v1.1.5).
     * Ditulis sekali saat setup pemilik baru selesai. TIDAK PERNAH
     * ditulis oleh sinkronisasi jarak jauh, jadi tidak bisa "ikut aktif"
     * dari server — beda dengan flag aktivasi yang bisa datang dari
     * dokumen kantor di server.
     */
    fun isOwnerSetupDone(): Boolean = prefs.getBoolean("owner_setup_done", false)

    fun setOwnerSetupDone() {
        prefs.edit().putBoolean("owner_setup_done", true).apply()
    }

    /**
     * ID Muse eksternal yang heartbeat-nya ditulis perangkat INI.
     * Hanya Muse yang bergabung lewat perangkat ini yang di-heartbeat di
     * sini — Muse yang bergabung dari perangkat lain di-heartbeat oleh
     * perangkatnya sendiri. Kalau tidak dibatasi begini, perangkat pemilik
     * akan membuat semua Muse eksternal terlihat "Terhubung" selamanya.
     */
    fun trackedPresenceIds(): Set<String> =
        prefs.getStringSet("presence_tracked$suffix", emptySet()) ?: emptySet()

    fun setTrackedPresenceIds(ids: Set<String>) {
        prefs.edit().putStringSet("presence_tracked$suffix", ids.toSet()).apply()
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

    // ---------- Laporan harian ----------

    private val reportsFile: File = File(appContext.filesDir, "daily_reports$suffix.json")

    /** Laporan harian tersimpan (terbaru dulu), maksimal 30 laporan. */
    suspend fun loadReports(): List<DailyReport> = withContext(Dispatchers.IO) {
        try {
            if (!reportsFile.exists()) return@withContext emptyList()
            val arr = gson.fromJson(reportsFile.readText(), Array<DailyReport>::class.java)
            (arr?.toList() ?: emptyList()).sortedByDescending { it.date }.take(30)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Simpan laporan hari ini (menggantikan laporan dengan tanggal yang sama). */
    suspend fun saveReport(report: DailyReport) = withContext(Dispatchers.IO) {
        try {
            val current = loadReports().filter { it.date != report.date }
            val updated = (listOf(report) + current)
                .sortedByDescending { it.date }.take(30)
            reportsFile.writeText(gson.toJson(updated))
        } catch (_: Exception) {
            // Gagal simpan: laporan di memori tetap tampil; tidak ada crash.
        }
    }
}
