package com.muse.kantorai.data

/** Status kerja seorang karyawan di kantor. */
enum class WorkStatus {
    LAGI_KERJA,
    MENUNGGU,
    SELESAI
}

/**
 * Status koneksi.
 * Karyawan internal SELALU "SIAP_INTERNAL" — mereka hidup di dalam aplikasi,
 * bukan koneksi live, jadi labelnya "Siap (internal)", BUKAN "Terhubung".
 * "TERHUBUNG" hanya untuk Muse eksternal yang bergabung lewat undangan
 * dan heartbeat-nya masih segar.
 */
enum class ConnectionStatus {
    SIAP_INTERNAL,
    TERHUBUNG,
    OFFLINE
}

enum class EmployeeKind {
    INTERNAL,
    EXTERNAL
}

enum class TaskKind {
    RISET,
    ARTIKEL,
    CAPTION,
    PUBLIKASI,
    UMUM
}

enum class TaskStatus {
    MENUNGGU,
    LAGI_KERJA,
    SELESAI,
    BUTUH_PERSETUJUAN
}

enum class ApprovalStatus {
    MENUNGGU,
    DISETUJUI,
    DITOLAK
}

data class Employee(
    val id: String,
    val name: String,
    val role: String,
    val kind: EmployeeKind,
    val connection: ConnectionStatus,
    val securityOk: Boolean = true,
    val workStatus: WorkStatus = WorkStatus.MENUNGGU,
    val currentTask: String? = null,
    /**
     * Waktu terakhir perangkat karyawan ini terlihat online (heartbeat).
     * Hanya dipakai untuk Muse eksternal: "Terhubung" bila lastSeenAt
     * kurang dari 5 menit yang lalu. Karyawan internal tidak memakai ini.
     */
    val lastSeenAt: Long? = null,
    /** Daftar skill karyawan (diisi lewat wizard tambah agen / edit). */
    val skills: List<String> = emptyList(),
    /** Batas tugas harian karyawan (kuota, default 10, bisa diubah pemilik). */
    val dailyLimit: Int = 10
)

data class TaskItem(
    val id: String,
    val title: String,
    val kind: TaskKind,
    val assigneeId: String,
    val status: TaskStatus,
    val resultText: String? = null,
    val campaign: String? = null,
    val sharedWithExternal: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** Jadwal pengingat tugas (epoch millis), null bila tanpa jadwal. */
    val dueAt: Long? = null,
    /** Waktu tugas diselesaikan (epoch millis), null bila belum selesai. */
    val completedAt: Long? = null
)

data class ChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val replyToId: String? = null,
    val mentions: List<String> = emptyList(),
    val isSystem: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
    /** Lampiran file dari server file kantor (null bila pesan teks biasa). */
    val attachment: FileAttachment? = null
)

/** Jenis lampiran file (ditentukan dari MIME/ekstensi saat upload). */
enum class FileKind {
    IMAGE,
    VIDEO,
    AUDIO,
    VOICE,
    FILE
}

/**
 * Metadata file yang dibagikan di kantor. File-nya sendiri tersimpan di
 * server file VPS milik pengguna (https://kantor.manstore.dpdns.org),
 * BUKAN di Firestore — di Firestore hanya metadata ini yang ikut pesan.
 * File di server OTOMATIS TERHAPUS setelah 24 jam (kebijakan server).
 */
data class FileAttachment(
    /** ID file di server (dipakai untuk download/hapus). */
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val kind: FileKind,
    /** Nama pengirim (pemilik/akun aktif) — tampil di layar File. */
    val senderName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/** Satu entri dari GET /list server file kantor. */
data class KantorFile(
    val id: String,
    val name: String,
    val size: Long,
    val created: String
)

data class Invite(
    val id: String,
    val code: String,
    /** Hash SHA-256 dari kode — kode aslinya tidak disimpan. */
    val tokenHash: String,
    val used: Boolean = false,
    val revoked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
)

data class ApprovalRequest(
    val id: String,
    val action: String,
    val detail: String,
    val status: ApprovalStatus = ApprovalStatus.MENUNGGU,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Satu akun Muse milik pemilik. Pemilik bisa punya lebih dari satu akun
 * dan berpindah antar akun; akun aktif adalah identitas yang dipakai saat
 * membuat tugas/pesan dan yang tampil sebagai karyawan "Muse" di kantor.
 * [color] adalah warna aksen akun (ARGB, dipakai sebagai dot/avatar).
 */
data class MuseAccount(
    val id: String,
    val name: String,
    val role: String,
    val color: Long = 0xFFD4AF37L,
    val createdAt: Long = System.currentTimeMillis()
)

/** Ringkasan harian otomatis: dibuat lokal dari data kantor hari itu. */
data class DailyReport(
    val date: String,
    val createdAt: Long = System.currentTimeMillis(),
    val doneCount: Int = 0,
    val inProgressCount: Int = 0,
    val overdueCount: Int = 0,
    val messageCount: Int = 0,
    val doneTitles: List<String> = emptyList(),
    val activeTitles: List<String> = emptyList(),
    val summaryText: String = ""
)

/**
 * Satu akun Creator/pemilik. Tiap Creator punya kantornya sendiri:
 * Creator default ("utama") memakai kantor "kantor-muse" (data lama),
 * Creator lain memakai kantor "kantor-muse-<id>".
 * ID adalah slug dari nama (stabil antar perangkat: Creator dengan nama
 * yang sama di perangkat lain membuka kantor yang sama).
 * Daftar Creator tersimpan lokal per perangkat (CreatorStore).
 */
data class CreatorAccount(
    val id: String,
    val name: String,
    val color: Long = 0xFFD4AF37L,
    val createdAt: Long = System.currentTimeMillis()
)

data class SecurityCheckResult(
    val id: String,
    val title: String,
    val detail: String,
    val passed: Boolean
)

/** Seluruh state kantor: disimpan lokal (file JSON, cache) dan disinkron ke Firestore. */
data class OfficeState(
    val version: Int = 1,
    val activated: Boolean = false,
    val employees: List<Employee> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val invites: List<Invite> = emptyList(),
    val approvals: List<ApprovalRequest> = emptyList(),
    val securityChecks: List<SecurityCheckResult> = emptyList(),
    /**
     * Status sinkronisasi online: true bila perangkat ini sudah masuk
     * (Auth anonim) dan menerima data dari server Firestore (bukan cache).
     * False saat offline atau sebelum sinkronisasi pertama.
     */
    val online: Boolean = false,
    /** Waktu terakhir data server berhasil diterima (epoch millis). */
    val lastSyncAt: Long? = null,
    /**
     * Obrolan sukarela antar-Muse: bila true (default), rantai balasan
     * antar-Muse di chat (balasan, @mention, umpan balik, revisi) boleh
     * jalan otomatis tanpa persetujuan pemilik per pesan. Bila false,
     * setiap langkah antar-Muse menunggu perintah/persetujuan pemilik.
     * Tindakan sensitif dan publikasi TETAP butuh persetujuan apa pun
     * posisi pengaturan ini.
     */
    val obrolanSukarela: Boolean = true,
    /** Daftar akun Muse milik pemilik (disinkron ke Firestore). */
    val accounts: List<MuseAccount> = emptyList(),
    /** ID akun Muse yang sedang aktif. */
    val activeAccountId: String? = null,
    /**
     * Urutan ruangan di Denah Kantor (ID karyawan, sesuai susunan pemilik).
     * Kosong = urutan bawaan (urutan daftar employees). Disimpan lokal
     * (Gson) dan disinkron ke dokumen kantor Firestore supaya sama di
     * semua perangkat. Diisi saat pemilik menukar posisi ruangan
     * (tekan-lama lalu seret di Denah Kantor).
     */
    val roomOrder: List<String> = emptyList()
)
