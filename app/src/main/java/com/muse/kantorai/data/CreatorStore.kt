package com.muse.kantorai.data

import android.content.Context
import com.google.gson.GsonBuilder

/**
 * Daftar akun Creator/pemilik — tersimpan LOKAL per perangkat
 * (SharedPreferences, JSON). Tiap Creator punya kantornya sendiri
 * (dokumen Firestore "kantor-muse" untuk Creator default, dan
 * "kantor-muse-<id>" untuk Creator lain).
 *
 * ID Creator adalah slug dari nama — stabil antar perangkat, jadi
 * Creator dengan nama yang sama di perangkat lain membuka kantor
 * yang sama. Daftar Creator sendiri tidak disinkron ke server.
 */
class CreatorStore(context: Context) {
    private val prefs = context.getSharedPreferences(
        "creator_accounts", Context.MODE_PRIVATE
    )
    private val gson = GsonBuilder().create()

    companion object {
        const val DEFAULT_CREATOR_ID = "utama"
        val DEFAULT_CREATOR = CreatorAccount(
            id = DEFAULT_CREATOR_ID,
            name = "Pemilik Utama",
            color = 0xFFD4AF37L
        )
    }

    fun loadCreators(): List<CreatorAccount> {
        val json = prefs.getString("creators", null) ?: return listOf(DEFAULT_CREATOR)
        return try {
            val arr = gson.fromJson(json, Array<CreatorAccount>::class.java)
            val list = arr?.toList() ?: emptyList()
            if (list.isEmpty()) listOf(DEFAULT_CREATOR) else list
        } catch (_: Exception) {
            listOf(DEFAULT_CREATOR)
        }
    }

    fun activeCreatorId(): String =
        prefs.getString("active_creator", DEFAULT_CREATOR_ID) ?: DEFAULT_CREATOR_ID

    fun saveCreators(creators: List<CreatorAccount>, activeId: String) {
        prefs.edit()
            .putString("creators", gson.toJson(creators))
            .putString("active_creator", activeId)
            .apply()
    }

    /** Slug stabil dari nama ("Dwi Tadarusman" → "dwi-tadarusman"). */
    fun slugFor(name: String): String {
        val base = name.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "creator" }
        return base
    }
}
