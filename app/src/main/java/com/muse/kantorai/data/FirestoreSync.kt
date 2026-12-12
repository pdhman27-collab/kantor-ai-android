package com.muse.kantorai.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Penerima data jarak jauh dari Firestore. Diimplementasikan oleh
 * [KantorRepository]: setiap potongan data yang datang dari server
 * digabungkan ke state lokal di sana.
 */
interface RemoteSink {
    fun onEmployees(remote: List<Employee>)
    fun onTasks(remote: List<TaskItem>)
    fun onMessages(remote: List<ChatMessage>)
    fun onInvites(remote: List<Invite>)
    fun onApprovals(remote: List<ApprovalRequest>)
    fun onOfficeActivated(activated: Boolean)
    fun onConnectivity(online: Boolean)
    fun onPresence(presence: Map<String, Long>)
    /**
     * Pengaturan kantor dari dokumen kantor. Nilai null berarti field
     * belum ada di server — perangkat memakai nilai lokalnya.
     */
    fun onOfficeSettings(obrolanSukarela: Boolean?, activeAccountId: String?, roomOrder: List<String>?)
    fun onAccounts(remote: List<MuseAccount>)
}

/**
 * Sinkronisasi Firestore untuk mode online.
 *
 * Struktur data (satu kantor bersama, ID tetap "kantor-muse"):
 * - offices/kantor-muse                      → { activated, obrolanSukarela,
 *                                                activeAccountId, roomOrder,
 *                                                updatedAt }
 * - offices/kantor-muse/employees/{id}       → Employee
 * - offices/kantor-muse/tasks/{id}           → TaskItem
 * - offices/kantor-muse/messages/{id}        → ChatMessage
 * - offices/kantor-muse/invites/{id}         → Invite (TANPA kode asli!)
 * - offices/kantor-muse/approvals/{id}       → ApprovalRequest
 * - offices/kantor-muse/accounts/{id}        → MuseAccount
 * - offices/kantor-muse/presence/{employeeId}→ { employeeId, name, kind, lastSeenAt }
 *
 * Keamanan:
 * - Identitas per perangkat memakai Firebase Auth ANONIM — tanpa nama,
 *   tanpa email, tanpa data pribadi pengguna.
 * - Kode undangan TIDAK PERNAH ditulis ke Firestore. Yang disimpan hanya
 *   hash SHA-256-nya; bergabung dilakukan dengan membandingkan hash dari
 *   kode yang dimasukkan. Jadi siapa pun yang membaca koleksi invites
 *   tidak bisa mendapatkan kode yang masih aktif.
 * - Pembatasan "hanya yang dibagikan yang terlihat" ditegakkan di kode
 *   aplikasi (lihat KantorRepository); aturan Firestore di firestore.rules
 *   adalah titik awal, bukan jaminan penuh.
 *
 * Offline: Firestore persistence aktif (lihat KantorApp), jadi baca/tulis
 * tetap jalan dari cache lokal saat tidak ada internet. Snapshot listener
 * Firebase menyertakan pending writes lokal, jadi data yang ditulis
 * sendiri tidak hilang dari tampilan saat offline.
 */
class FirestoreSync(
    private val sink: RemoteSink,
    private val officeId: String = OFFICE_ID
) {

    companion object {
        /** Kantor default (Creator "utama") — dipakai data lama. */
        const val OFFICE_ID = "kantor-muse"
        const val HEARTBEAT_INTERVAL_MS = 60_000L
        const val ONLINE_WINDOW_MS = 5 * 60 * 1000L

        /** ID dokumen kantor untuk Creator tertentu. */
        fun officeIdFor(creatorId: String): String =
            if (creatorId == "utama") OFFICE_ID else "$OFFICE_ID-$creatorId"
    }

    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val listeners = mutableListOf<ListenerRegistration>()
    private val presenceTargets = mutableMapOf<String, String>() // employeeId -> nama
    private var heartbeatJob: Job? = null

    /** Tulis yang masuk sebelum masuk (Auth) selesai: ditahan lalu dikirim. */
    private val pendingWrites = mutableListOf<suspend () -> Unit>()

    @Volatile
    var signedIn: Boolean = false
        private set

    private fun officeRef() = db.collection("offices").document(officeId)
    private fun col(name: String) = officeRef().collection(name)

    /** Masuk anonim, lalu pasang listener + heartbeat. Aman dipanggil berkali-kali. */
    fun start() {
        scope.launch {
            try {
                if (auth.currentUser == null) {
                    auth.signInAnonymously().await()
                }
                signedIn = auth.currentUser != null
                if (!signedIn) return@launch
                flushPending()
                attachListeners()
                startHeartbeat()
            } catch (_: Exception) {
                signedIn = false
            }
        }
    }

    fun stop() {
        listeners.forEach { it.remove() }
        listeners.clear()
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    // ---------- Tulis (write-through) ----------

    private fun enqueueWrite(block: suspend () -> Unit) {
        if (signedIn) {
            scope.launch { runCatching { block() } }
        } else {
            synchronized(pendingWrites) {
                if (pendingWrites.size < 500) pendingWrites.add(block)
            }
        }
    }

    private fun flushPending() {
        val list = synchronized(pendingWrites) {
            pendingWrites.toList().also { pendingWrites.clear() }
        }
        list.forEach { block ->
            scope.launch { runCatching { block() } }
        }
    }

    fun pushOffice(activated: Boolean) = enqueueWrite {
        officeRef().set(
            mapOf("activated" to activated, "updatedAt" to System.currentTimeMillis()),
            SetOptions.merge()
        ).await()
    }

    /**
     * Tulis pengaturan kantor ke dokumen kantor (merge — field yang
     * tidak diisi tidak berubah). Dipakai untuk toggle obrolan sukarela,
     * akun aktif, dan urutan ruangan, supaya berlaku di semua perangkat.
     */
    fun pushOfficeSettings(
        obrolanSukarela: Boolean? = null,
        activeAccountId: String? = null,
        roomOrder: List<String>? = null
    ) = enqueueWrite {
        val fields = mutableMapOf<String, Any>(
            "updatedAt" to System.currentTimeMillis()
        )
        if (obrolanSukarela != null) fields["obrolanSukarela"] = obrolanSukarela
        if (activeAccountId != null) fields["activeAccountId"] = activeAccountId
        if (roomOrder != null) fields["roomOrder"] = roomOrder
        officeRef().set(fields, SetOptions.merge()).await()
    }

    fun pushAccount(acc: MuseAccount) = enqueueWrite {
        col("accounts").document(acc.id).set(accountToMap(acc)).await()
    }

    fun deleteAccount(accountId: String) = enqueueWrite {
        col("accounts").document(accountId).delete().await()
    }

    /** Hapus dokumen karyawan (dipakai saat akun dihapus / migrasi legacy). */
    fun deleteEmployee(employeeId: String) = enqueueWrite {
        col("employees").document(employeeId).delete().await()
    }

    fun pushEmployee(e: Employee) = enqueueWrite {
        col("employees").document(e.id).set(employeeToMap(e)).await()
    }

    fun pushTask(t: TaskItem) = enqueueWrite {
        col("tasks").document(t.id).set(taskToMap(t)).await()
    }

    fun pushMessage(m: ChatMessage) = enqueueWrite {
        col("messages").document(m.id).set(messageToMap(m)).await()
    }

    /** Menulis undangan TANPA kode aslinya — hanya hash + status. */
    fun pushInvite(inv: Invite) = enqueueWrite {
        col("invites").document(inv.id).set(inviteToMap(inv)).await()
    }

    fun pushApproval(a: ApprovalRequest) = enqueueWrite {
        col("approvals").document(a.id).set(approvalToMap(a)).await()
    }

    /**
     * Hapus semua dokumen tugas dan pesan di server. [exceptId] adalah
     * ID pesan yang harus dipertahankan (pemberitahuan "data dihapus"
     * yang dibuat bersamaan) — tanpanya, pesan itu bisa ikut terhapus
     * bila penghapusan membaca koleksi setelah pesan ditulis.
     */
    fun deleteAllTasksAndMessages(exceptId: String? = null) = enqueueWrite {
        val batch = db.batch()
        col("tasks").get().await().documents.forEach { batch.delete(it.reference) }
        col("messages").get().await().documents.forEach {
            if (it.id != exceptId) batch.delete(it.reference)
        }
        batch.commit().await()
    }

    /** Hapus dokumen presence (dipakai saat akses Muse eksternal dicabut). */
    fun removePresence(employeeId: String) = enqueueWrite {
        col("presence").document(employeeId).delete().await()
    }

    // ---------- Presence / heartbeat ----------

    /** Daftarkan Muse eksternal yang heartbeat-nya ditulis perangkat ini. */
    fun trackPresence(employeeId: String, name: String) {
        presenceTargets[employeeId] = name
        scope.launch { pushPresenceNow(employeeId, name) }
    }

    fun untrackPresence(employeeId: String) {
        presenceTargets.remove(employeeId)
    }

    private fun pushPresenceNow(employeeId: String, name: String) = enqueueWrite {
        pushPresenceDoc(employeeId, name, System.currentTimeMillis())
    }

    private suspend fun pushPresenceDoc(employeeId: String, name: String, at: Long) {
        col("presence").document(employeeId).set(
            mapOf(
                "employeeId" to employeeId,
                "name" to name,
                "kind" to EmployeeKind.EXTERNAL.name,
                "lastSeenAt" to at
            ),
            SetOptions.merge()
        ).await()
    }

    private fun startHeartbeat() {
        if (heartbeatJob != null) return
        heartbeatJob = scope.launch {
            while (true) {
                delay(HEARTBEAT_INTERVAL_MS)
                val now = System.currentTimeMillis()
                presenceTargets.toMap().forEach { (id, name) ->
                    runCatching { pushPresenceDoc(id, name, now) }
                }
            }
        }
    }

    // ---------- Listener (baca) ----------

    private fun attachListeners() {
        // Status kantor + konektivitas (metadata: cache vs server).
        listeners += officeRef().addSnapshotListener(MetadataChanges.INCLUDE) { snap, _ ->
            if (snap == null) return@addSnapshotListener
            sink.onConnectivity(!snap.metadata.isFromCache)
            val activated = snap.getBoolean("activated") ?: false
            sink.onOfficeActivated(activated)
            sink.onOfficeSettings(
                snap.getBoolean("obrolanSukarela"),
                snap.getString("activeAccountId"),
                (snap.get("roomOrder") as? List<*>)?.mapNotNull { it as? String }
            )
        }
        listeners += col("employees").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            sink.onEmployees(snap.documents.mapNotNull { employeeFrom(it) })
        }
        listeners += col("tasks").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            sink.onTasks(
                snap.documents.mapNotNull { taskFrom(it) }.sortedBy { it.createdAt }
            )
        }
        listeners += col("messages").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            sink.onMessages(
                snap.documents.mapNotNull { messageFrom(it) }.sortedBy { it.timestamp }
            )
        }
        listeners += col("invites").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            sink.onInvites(snap.documents.mapNotNull { inviteFrom(it) })
        }
        listeners += col("approvals").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            sink.onApprovals(
                snap.documents.mapNotNull { approvalFrom(it) }.sortedBy { it.createdAt }
            )
        }
        listeners += col("accounts").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            sink.onAccounts(
                snap.documents.mapNotNull { accountFrom(it) }.sortedBy { it.createdAt }
            )
        }
        listeners += col("presence").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            val map = mutableMapOf<String, Long>()
            snap.documents.forEach { doc ->
                val id = doc.getString("employeeId") ?: doc.id
                val at = doc.getLong("lastSeenAt") ?: return@forEach
                map[id] = at
            }
            sink.onPresence(map)
        }
    }

    // ---------- Pemetaan dokumen <-> model ----------

    private fun employeeToMap(e: Employee): Map<String, Any?> = mapOf(
        "id" to e.id,
        "name" to e.name,
        "role" to e.role,
        "kind" to e.kind.name,
        "connection" to e.connection.name,
        "securityOk" to e.securityOk,
        "workStatus" to e.workStatus.name,
        "currentTask" to e.currentTask,
        "lastSeenAt" to e.lastSeenAt,
        "skills" to e.skills,
        "dailyLimit" to e.dailyLimit
    ).filterValues { it != null }

    private fun employeeFrom(d: DocumentSnapshot): Employee? {
        val data = d.data ?: return null
        val name = data["name"] as? String ?: return null
        return Employee(
            id = data["id"] as? String ?: d.id,
            name = name,
            role = data["role"] as? String ?: "",
            kind = enumValueOrDefault(data["kind"] as? String, EmployeeKind.INTERNAL),
            connection = enumValueOrDefault(
                data["connection"] as? String, ConnectionStatus.OFFLINE
            ),
            securityOk = data["securityOk"] as? Boolean ?: true,
            workStatus = enumValueOrDefault(
                data["workStatus"] as? String, WorkStatus.MENUNGGU
            ),
            currentTask = data["currentTask"] as? String,
            lastSeenAt = (data["lastSeenAt"] as? Number)?.toLong(),
            skills = (data["skills"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
            dailyLimit = (data["dailyLimit"] as? Number)?.toInt() ?: 10
        )
    }

    private fun taskToMap(t: TaskItem): Map<String, Any?> = mapOf(
        "id" to t.id,
        "title" to t.title,
        "kind" to t.kind.name,
        "assigneeId" to t.assigneeId,
        "status" to t.status.name,
        "resultText" to t.resultText,
        "campaign" to t.campaign,
        "sharedWithExternal" to t.sharedWithExternal,
        "createdAt" to t.createdAt,
        "dueAt" to t.dueAt,
        "completedAt" to t.completedAt
    ).filterValues { it != null }

    private fun taskFrom(d: DocumentSnapshot): TaskItem? {
        val data = d.data ?: return null
        val title = data["title"] as? String ?: return null
        return TaskItem(
            id = data["id"] as? String ?: d.id,
            title = title,
            kind = enumValueOrDefault(data["kind"] as? String, TaskKind.UMUM),
            assigneeId = data["assigneeId"] as? String ?: "",
            status = enumValueOrDefault(data["status"] as? String, TaskStatus.MENUNGGU),
            resultText = data["resultText"] as? String,
            campaign = data["campaign"] as? String,
            sharedWithExternal = data["sharedWithExternal"] as? Boolean ?: false,
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
            dueAt = (data["dueAt"] as? Number)?.toLong(),
            completedAt = (data["completedAt"] as? Number)?.toLong()
        )
    }

    private fun accountToMap(a: MuseAccount): Map<String, Any?> = mapOf(
        "id" to a.id,
        "name" to a.name,
        "role" to a.role,
        "color" to a.color,
        "createdAt" to a.createdAt
    )

    private fun accountFrom(d: DocumentSnapshot): MuseAccount? {
        val data = d.data ?: return null
        val name = data["name"] as? String ?: return null
        return MuseAccount(
            id = data["id"] as? String ?: d.id,
            name = name,
            role = data["role"] as? String ?: "",
            color = (data["color"] as? Number)?.toLong() ?: 0xFFD4AF37L,
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun messageToMap(m: ChatMessage): Map<String, Any?> = mapOf(
        "id" to m.id,
        "senderId" to m.senderId,
        "senderName" to m.senderName,
        "text" to m.text,
        "replyToId" to m.replyToId,
        "mentions" to m.mentions,
        "isSystem" to m.isSystem,
        "timestamp" to m.timestamp,
        // Lampiran file (server file VPS — di Firestore hanya metadata).
        // Versi lama mengabaikan field baru ini dengan aman.
        "attId" to m.attachment?.id,
        "attName" to m.attachment?.name,
        "attMime" to m.attachment?.mime,
        "attSize" to m.attachment?.size,
        "attKind" to m.attachment?.kind?.name,
        "attSender" to m.attachment?.senderName,
        "attCreated" to m.attachment?.createdAt
    ).filterValues { it != null }

    private fun messageFrom(d: DocumentSnapshot): ChatMessage? {
        val data = d.data ?: return null
        val text = data["text"] as? String ?: return null
        val attId = data["attId"] as? String
        val attachment = if (attId != null) {
            FileAttachment(
                id = attId,
                name = data["attName"] as? String ?: "file",
                mime = data["attMime"] as? String ?: "application/octet-stream",
                size = (data["attSize"] as? Number)?.toLong() ?: 0L,
                kind = enumValueOrDefault(data["attKind"] as? String, FileKind.FILE),
                senderName = data["attSender"] as? String ?: "",
                createdAt = (data["attCreated"] as? Number)?.toLong() ?: 0L
            )
        } else null
        return ChatMessage(
            id = data["id"] as? String ?: d.id,
            senderId = data["senderId"] as? String ?: "",
            senderName = data["senderName"] as? String ?: "",
            text = text,
            replyToId = data["replyToId"] as? String,
            mentions = (data["mentions"] as? List<*>)
                ?.mapNotNull { it as? String } ?: emptyList(),
            isSystem = data["isSystem"] as? Boolean ?: false,
            timestamp = (data["timestamp"] as? Number)?.toLong() ?: 0L,
            attachment = attachment
        )
    }

    private fun inviteToMap(inv: Invite): Map<String, Any?> = mapOf(
        "id" to inv.id,
        "tokenHash" to inv.tokenHash,
        "used" to inv.used,
        "revoked" to inv.revoked,
        "createdAt" to inv.createdAt,
        "expiresAt" to inv.expiresAt
    )

    private fun inviteFrom(d: DocumentSnapshot): Invite? {
        val data = d.data ?: return null
        val tokenHash = data["tokenHash"] as? String ?: return null
        return Invite(
            id = data["id"] as? String ?: d.id,
            code = "", // Kode asli tidak pernah disimpan di server.
            tokenHash = tokenHash,
            used = data["used"] as? Boolean ?: false,
            revoked = data["revoked"] as? Boolean ?: false,
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
            expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun approvalToMap(a: ApprovalRequest): Map<String, Any?> = mapOf(
        "id" to a.id,
        "action" to a.action,
        "detail" to a.detail,
        "status" to a.status.name,
        "createdAt" to a.createdAt
    )

    private fun approvalFrom(d: DocumentSnapshot): ApprovalRequest? {
        val data = d.data ?: return null
        val action = data["action"] as? String ?: return null
        return ApprovalRequest(
            id = data["id"] as? String ?: d.id,
            action = action,
            detail = data["detail"] as? String ?: "",
            status = enumValueOrDefault(
                data["status"] as? String, ApprovalStatus.MENUNGGU
            ),
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L
        )
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(
        raw: String?,
        default: T
    ): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
