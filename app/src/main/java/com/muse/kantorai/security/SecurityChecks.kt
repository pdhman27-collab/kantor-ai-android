package com.muse.kantorai.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.gson.Gson
import com.muse.kantorai.data.LocalStore
import com.muse.kantorai.data.OfficeState
import com.muse.kantorai.data.SecurityCheckResult
import com.muse.kantorai.data.SeedData
import com.muse.kantorai.data.EmployeeKind

/**
 * Gerbang Pemeriksaan Keamanan Instalasi: 5 cek yang semuanya
 * dievaluasi dari kondisi lokal nyata di perangkat.
 * Kantor hanya bisa diaktifkan kalau semuanya lulus.
 */
object SecurityChecks {

    private val suspiciousPatterns = listOf(
        Regex("(?i)\\b(mnemonic|seed phrase|frasa pemulihan)\\b"),
        Regex("(?i)(private key|kunci privat)"),
        Regex("(?i)(api[_-]?key|token)\\s*[:=]"),
        Regex("(?i)\\b0x[0-9a-f]{40}\\b")
    )

    private val dangerousPermissions = listOf(
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.CAMERA",
        "android.permission.RECORD_AUDIO",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.READ_CONTACTS"
    )

    fun run(context: Context, store: LocalStore, state: OfficeState): List<SecurityCheckResult> {
        return listOf(
            checkSource(context),
            checkDataIntegrity(store),
            checkPermissions(context),
            checkEmployees(),
            checkSuspiciousData(state)
        )
    }

    /** 1. Sumber resmi: nama paket harus cocok; sumber instalasi dicatat. */
    private fun checkSource(context: Context): SecurityCheckResult {
        val pkg = context.packageName
        val installer: String? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(pkg).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(pkg)
            }
        } catch (_: Exception) {
            null
        }
        val ok = pkg == "com.muse.kantorai"
        val detail = when (installer) {
            "com.android.vending" -> "Diinstal dari Google Play Store."
            null -> "Diinstal dari file APK (sideload). Paket terverifikasi: $pkg."
            else -> "Diinstal dari: $installer. Paket terverifikasi: $pkg."
        }
        return SecurityCheckResult("sumber-resmi", "Sumber resmi", detail, ok)
    }

    /** 2. Integritas data: file state lokal harus bisa dibaca dan versinya valid. */
    private fun checkDataIntegrity(store: LocalStore): SecurityCheckResult {
        if (!store.stateFileExists()) {
            return SecurityCheckResult(
                "integritas-data",
                "Integritas data",
                "Belum ada data tersimpan — tidak ada kerusakan.",
                true
            )
        }
        return try {
            val parsed = Gson().fromJson(store.readRawState(), OfficeState::class.java)
            if (parsed != null && parsed.version == 1) {
                SecurityCheckResult(
                    "integritas-data",
                    "Integritas data",
                    "File data lokal terbaca dan versinya valid (v1).",
                    true
                )
            } else {
                SecurityCheckResult(
                    "integritas-data",
                    "Integritas data",
                    "File data tidak valid.",
                    false
                )
            }
        } catch (e: Exception) {
            SecurityCheckResult(
                "integritas-data",
                "Integritas data",
                "File data rusak: ${e.message}",
                false
            )
        }
    }

    /** 3. Izin & akses: aplikasi ini tidak meminta izin berbahaya apa pun.
     *  INTERNET adalah izin normal (bukan berbahaya) dan dipakai hanya
     *  untuk sinkronisasi Firestore. */
    private fun checkPermissions(context: Context): SecurityCheckResult {
        val granted = dangerousPermissions.filter {
            context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }
        return if (granted.isEmpty()) {
            SecurityCheckResult(
                "izin-akses",
                "Izin & akses",
                "0 izin berbahaya aktif. Internet dipakai hanya untuk sinkronisasi Firebase (Firestore).",
                true
            )
        } else {
            SecurityCheckResult(
                "izin-akses",
                "Izin & akses",
                "Izin berbahaya aktif: ${granted.joinToString()}.",
                false
            )
        }
    }

    /** 4. Keutuhan karyawan internal: 8 karyawan, ID unik, jabatan valid. */
    private fun checkEmployees(): SecurityCheckResult {
        val list = SeedData.employees
        val idsUnique = list.map { it.id }.toSet().size == list.size
        val ok = list.size == 8 && idsUnique &&
            list.all { it.kind == EmployeeKind.INTERNAL && it.role.isNotBlank() }
        return SecurityCheckResult(
            "karyawan-internal",
            "Keutuhan karyawan internal",
            if (ok) "8 karyawan internal lengkap, ID unik, jabatan valid."
            else "Daftar karyawan internal tidak lengkap atau rusak.",
            ok
        )
    }

    /** 5. Data mencurigakan: pindai catatan lokal untuk pola seed phrase / kunci / token. */
    private fun checkSuspiciousData(state: OfficeState): SecurityCheckResult {
        val texts = state.messages.map { it.text } +
            state.tasks.flatMap { listOfNotNull(it.title, it.resultText) }
        val hits = texts.count { text -> suspiciousPatterns.any { it.containsMatchIn(text) } }
        return if (hits == 0) {
            SecurityCheckResult(
                "data-mencurigakan",
                "Data mencurigakan",
                "Memindai ${texts.size} catatan lokal — tidak ada pola mencurigakan (seed phrase, private key, token).",
                true
            )
        } else {
            SecurityCheckResult(
                "data-mencurigakan",
                "Data mencurigakan",
                "Ditemukan $hits catatan dengan pola mencurigakan. Periksa sebelum mengaktifkan.",
                false
            )
        }
    }
}
