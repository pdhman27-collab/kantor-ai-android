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
    val lastSeenAt: Long? = null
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
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val replyToId: String? = null,
    val mentions: List<String> = emptyList(),
    val isSystem: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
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
    val lastSyncAt: Long? = null
)
