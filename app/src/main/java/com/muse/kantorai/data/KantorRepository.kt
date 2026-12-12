package com.muse.kantorai.data

import android.content.Context
import com.muse.kantorai.engine.CommandType
import com.muse.kantorai.engine.DirectorEngine
import com.muse.kantorai.security.SecurityChecks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.UUID

/**
 * Satu-satunya sumber state kantor.
 *
 * Dua lapis penyimpanan:
 * 1. Lokal (LocalStore: file JSON + SharedPreferences) — cache dan
 *    fallback saat offline; selalu ditulis di setiap perubahan.
 * 2. Firestore (FirestoreSync) — server bersama. Setiap perubahan lokal
 *    juga ditulis ke Firestore (write-through); perubahan dari perangkat
 *    lain masuk lewat snapshot listener dan digabungkan ke state.
 *
 * Aturan gabung (merge): potongan data jarak jauh MENGGANTIKAN potongan
 * lokal berdasarkan ID dokumen — kecuali bila koleksi jarak jauh masih
 * kosong sementara lokal berisi data: saat itu data lokal diunggah dulu
 * (seed) supaya perangkat pertama tidak terhapus oleh perangkat kedua
 * yang masih kosong. Kode undangan asli tidak pernah keluar dari
 * perangkat pembuatnya (hanya hash yang disinkron).
 */
class KantorRepository(context: Context) : RemoteSink {
    private val store = LocalStore(context)
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sync = FirestoreSync(this)
    private var syncStarted = false

    /** Koleksi yang sudah pernah di-seed/diisi dari server (anti hapus-ulang). */
    private val seeded = mutableSetOf<String>()

    /** Peta presence terakhir: employeeId -> lastSeenAt (dari Firestore). */
    private var presenceMap: Map<String, Long> = emptyMap()

    /** Apakah dokumen kantor di server sudah menandai activated. */
    private var remoteActivated = false

    private val _state = MutableStateFlow(OfficeState(activated = store.isActivated()))
    val state: StateFlow<OfficeState> = _state.asStateFlow()

    private val _gateChecks = MutableStateFlow<List<SecurityCheckResult>>(emptyList())
    val gateChecks: StateFlow<List<SecurityCheckResult>> = _gateChecks.asStateFlow()

    init {
        scope.launch {
            store.loadState()?.let { saved ->
                _state.value = saved.copy(activated = store.isActivated())
            }
            // Sinkronisasi jalan sejak awal (bahkan sebelum gerbang): masuk
            // anonim tidak memakai data pribadi apa pun.
            startSync()
        }
    }

    private fun mutate(transform: (OfficeState) -> OfficeState) {
        _state.update(transform)
        val snapshot = _state.value
        scope.launch(Dispatchers.IO) { store.saveState(snapshot) }
    }

    private fun startSync() {
        if (syncStarted) return
        syncStarted = true
        sync.start()
        // Heartbeat hanya untuk Muse eksternal yang bergabung lewat
        // perangkat ini (lihat LocalStore.trackedPresenceIds).
        store.trackedPresenceIds().forEach { id ->
            _state.value.employees.firstOrNull { it.id == id }?.let {
                sync.trackPresence(it.id, it.name)
            }
        }
    }

    private fun systemMessage(text: String): ChatMessage = ChatMessage(
        id = UUID.randomUUID().toString(),
        senderId = "system",
        senderName = "Sistem",
        text = text,
        isSystem = true
    )

    private fun postMessage(message: ChatMessage) {
        mutate { it.copy(messages = it.messages + message) }
        sync.pushMessage(message)
    }

    private fun postEmployeeMessage(employeeId: String, name: String, text: String) {
        postMessage(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                senderId = employeeId,
                senderName = name,
                text = text,
                mentions = DirectorEngine.mentionedEmployees(text)
            )
        )
    }

    // ---------- RemoteSink: data yang datang dari Firestore ----------

    override fun onEmployees(remote: List<Employee>) {
        val local = _state.value.employees
        if (remote.isEmpty() && local.isNotEmpty() && seeded.add("employees")) {
            local.forEach { sync.pushEmployee(it) }
            return
        }
        if (remote.isNotEmpty()) seeded.add("employees")
        val merged = applyPresence(remote)
        if (merged != local) mutate { it.copy(employees = merged) }
    }

    override fun onTasks(remote: List<TaskItem>) {
        val local = _state.value.tasks
        if (remote.isEmpty() && local.isNotEmpty() && seeded.add("tasks")) {
            local.forEach { sync.pushTask(it) }
            return
        }
        if (remote.isNotEmpty()) seeded.add("tasks")
        if (remote != local) mutate { it.copy(tasks = remote) }
    }

    override fun onMessages(remote: List<ChatMessage>) {
        val local = _state.value.messages
        if (remote.isEmpty() && local.isNotEmpty() && seeded.add("messages")) {
            local.forEach { sync.pushMessage(it) }
            return
        }
        if (remote.isNotEmpty()) seeded.add("messages")
        if (remote != local) mutate { it.copy(messages = remote) }
    }

    override fun onInvites(remote: List<Invite>) {
        val local = _state.value.invites
        if (remote.isEmpty() && local.isNotEmpty() && seeded.add("invites")) {
            local.forEach { sync.pushInvite(it) }
            return
        }
        if (remote.isNotEmpty()) seeded.add("invites")
        // Kode asli hanya ada di perangkat pembuat undangan; dari server
        // yang datang hanya hash — pertahankan kode lokal bila ID-nya sama.
        val localCodes = local.associate { it.id to it.code }
        val merged = remote.map { it.copy(code = localCodes[it.id] ?: "") }
        if (merged != local) mutate { it.copy(invites = merged) }
    }

    override fun onApprovals(remote: List<ApprovalRequest>) {
        val local = _state.value.approvals
        if (remote.isEmpty() && local.isNotEmpty() && seeded.add("approvals")) {
            local.forEach { sync.pushApproval(it) }
            return
        }
        if (remote.isNotEmpty()) seeded.add("approvals")
        if (remote != local) mutate { it.copy(approvals = remote) }
    }

    override fun onOfficeActivated(activated: Boolean) {
        remoteActivated = activated
        if (activated && !_state.value.activated) {
            // Kantor sudah aktif di server (perangkat lain): ikut aktif
            // tanpa menimpa karyawan/pesan — listener akan mengisinya.
            mutate { it.copy(activated = true) }
            store.setActivated(true)
        } else if (!activated && _state.value.activated) {
            sync.pushOffice(true)
        }
    }

    override fun onConnectivity(online: Boolean) {
        mutate {
            it.copy(
                online = online,
                lastSyncAt = if (online) System.currentTimeMillis() else it.lastSyncAt
            )
        }
    }

    override fun onPresence(presence: Map<String, Long>) {
        presenceMap = presence
        mutate { it.copy(employees = applyPresence(it.employees)) }
    }

    /**
     * Turunkan status koneksi Muse eksternal dari presence terakhir:
     * "Terhubung" hanya bila lastSeenAt kurang dari 5 menit lalu.
     * Karyawan internal tidak disentuh; Muse eksternal yang belum punya
     * catatan presence dibiarkan apa adanya (tidak ditebak).
     */
    private fun applyPresence(employees: List<Employee>): List<Employee> {
        if (presenceMap.isEmpty()) return employees
        val now = System.currentTimeMillis()
        return employees.map { e ->
            if (e.kind != EmployeeKind.EXTERNAL) return@map e
            val seen = presenceMap[e.id] ?: return@map e
            val connected = now - seen < FirestoreSync.ONLINE_WINDOW_MS
            e.copy(
                lastSeenAt = seen,
                connection = if (connected) ConnectionStatus.TERHUBUNG
                else ConnectionStatus.OFFLINE
            )
        }
    }

    // ---------- Gerbang keamanan ----------

    fun runGateChecks() {
        _gateChecks.value = SecurityChecks.run(appContext, store, _state.value)
    }

    fun allGateChecksPassed(): Boolean =
        _gateChecks.value.isNotEmpty() && _gateChecks.value.all { it.passed }

    fun activate() {
        val activationMessage = systemMessage(
            "Pemeriksaan keamanan instalasi lulus — pemilik mengaktifkan Kantor Muse. Selamat bekerja!"
        )
        if (remoteActivated) {
            // Kantor sudah aktif di server: jangan timpa karyawan/pesan
            // yang sudah ada di sana; cukup tandai aktif secara lokal.
            mutate { it.copy(activated = true) }
            store.setActivated(true)
        } else {
            mutate {
                it.copy(
                    activated = true,
                    employees = SeedData.employees,
                    messages = listOf(activationMessage)
                )
            }
            store.setActivated(true)
            sync.pushOffice(true)
            SeedData.employees.forEach { sync.pushEmployee(it) }
            sync.pushMessage(activationMessage)
        }
        startSync()
    }

    // ---------- Obrolan & Director ----------

    fun sendOwnerMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        postMessage(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                senderId = SeedData.OWNER_ID,
                senderName = SeedData.OWNER_NAME,
                text = clean,
                mentions = DirectorEngine.mentionedEmployees(clean)
            )
        )
        when (DirectorEngine.classify(clean)) {
            CommandType.KAMPANYE -> startCampaign(DirectorEngine.extractProduct(clean))
            CommandType.PUBLIKASI -> requestPublication()
            CommandType.SAPAAN -> postEmployeeMessage("emp_muse", "Muse", DirectorEngine.directReply(clean))
            CommandType.UMUM -> {
                val mentioned = DirectorEngine.mentionedEmployees(clean)
                val target = mentioned.firstOrNull()?.let { name ->
                    SeedData.employees.firstOrNull { it.name == name }
                }
                if (target != null) {
                    postEmployeeMessage(
                        target.id,
                        target.name,
                        "Siap, ${SeedData.OWNER_NAME}. Saya terima pesannya — saya cek dulu, nanti saya laporkan di sini."
                    )
                } else {
                    postEmployeeMessage("emp_muse", "Muse", DirectorEngine.directReply(clean))
                }
            }
        }
    }

    /**
     * Rantai kampanye: riset (Citra) → artikel (Damar) → caption (Faris),
     * dengan estafet, mention @nama, dan masukan silang yang terlihat di chat.
     * Draf dibuat di perangkat (template lokal) lalu disinkron ke Firestore.
     */
    private fun startCampaign(product: String) {
        scope.launch {
            postEmployeeMessage(
                "emp_ara", "Ara",
                "Baik. Kampanye \"$product\" saya teruskan ke Citra untuk riset, lalu Damar menulis artikelnya, dan Faris menyiapkan caption. Saya awasi setiap langkahnya."
            )
            delay(900)

            // Langkah 1 — Riset (Citra)
            val risetId = addTask("Riset produk: $product", TaskKind.RISET, "emp_citra", product)
            setWork("emp_citra", WorkStatus.LAGI_KERJA, "Riset produk: $product")
            delay(1400)
            val risetDraft = DirectorEngine.researchDraft(product)
            postEmployeeMessage("emp_citra", "Citra", risetDraft)
            completeTask(risetId, risetDraft)
            setWork("emp_citra", WorkStatus.SELESAI, null)

            // Langkah 2 — Artikel (Damar), dengan masukan ke Citra
            val artikelId = addTask("Artikel: $product", TaskKind.ARTIKEL, "emp_damar", product)
            setWork("emp_damar", WorkStatus.LAGI_KERJA, "Menulis artikel")
            delay(1200)
            val artikelDraft = DirectorEngine.articleDraft(product)
            postEmployeeMessage(
                "emp_damar", "Damar",
                "@Citra terima kasih risetnya — saya pakai angle target pasarnya. Berikut draf artikelnya:\n\n$artikelDraft"
            )
            completeTask(artikelId, artikelDraft)
            setWork("emp_damar", WorkStatus.SELESAI, null)

            // Langkah 3 — Caption (Faris), dengan masukan ke Damar
            val captionId = addTask("Caption: $product", TaskKind.CAPTION, "emp_faris", product)
            setWork("emp_faris", WorkStatus.LAGI_KERJA, "Menyiapkan caption")
            delay(1200)
            val captionDraft = DirectorEngine.captionDraft(product)
            postEmployeeMessage(
                "emp_faris", "Faris",
                "@Damar artikelnya sudah saya baca — caption saya sesuaikan dengan nadanya:\n\n$captionDraft"
            )
            completeTask(captionId, captionDraft)
            setWork("emp_faris", WorkStatus.SELESAI, null)

            postEmployeeMessage(
                "emp_ara", "Ara",
                "Kampanye \"$product\" selesai: riset, artikel, dan caption sudah ada di tugas. Kalau mau dipublikasikan, ketik \"posting sekarang\" — saya minta persetujuan kamu dulu sebelum apa pun dikirim."
            )
        }
    }

    private fun addTask(title: String, kind: TaskKind, assigneeId: String, campaign: String?): String {
        val item = TaskItem(
            id = UUID.randomUUID().toString(),
            title = title,
            kind = kind,
            assigneeId = assigneeId,
            status = TaskStatus.LAGI_KERJA,
            campaign = campaign,
            sharedWithExternal = true
        )
        mutate { state -> state.copy(tasks = state.tasks + item) }
        sync.pushTask(item)
        return item.id
    }

    private fun completeTask(taskId: String, resultText: String) {
        mutate { state ->
            state.copy(
                tasks = state.tasks.map {
                    if (it.id == taskId) it.copy(status = TaskStatus.SELESAI, resultText = resultText) else it
                }
            )
        }
        _state.value.tasks.firstOrNull { it.id == taskId }?.let { sync.pushTask(it) }
    }

    private fun setWork(employeeId: String, status: WorkStatus, currentTask: String?) {
        mutate { state ->
            state.copy(
                employees = state.employees.map {
                    if (it.id == employeeId) it.copy(workStatus = status, currentTask = currentTask) else it
                }
            )
        }
        _state.value.employees.firstOrNull { it.id == employeeId }?.let { sync.pushEmployee(it) }
    }

    // ---------- Publikasi & persetujuan ----------

    private fun requestPublication() {
        val req = ApprovalRequest(
            id = UUID.randomUUID().toString(),
            action = "Publikasi konten",
            detail = "Menerbitkan konten kampanye terakhir ke media sosial (simulasi lokal — tidak benar-benar memposting)."
        )
        mutate { it.copy(approvals = it.approvals + req) }
        sync.pushApproval(req)
        postEmployeeMessage(
            "emp_ara", "Ara",
            "Baik — saya buatkan permintaan persetujuan publikasi. Cek bagian Persetujuan di Denah Kantor: tidak ada yang dikirim sebelum kamu menyetujui."
        )
    }

    fun requestSensitiveAction(action: String, detail: String) {
        val req = ApprovalRequest(
            id = UUID.randomUUID().toString(),
            action = action,
            detail = detail
        )
        mutate { it.copy(approvals = it.approvals + req) }
        sync.pushApproval(req)
    }

    fun decideApproval(id: String, approve: Boolean) {
        val req = _state.value.approvals.firstOrNull { it.id == id } ?: return
        val status = if (approve) ApprovalStatus.DISETUJUI else ApprovalStatus.DITOLAK
        mutate { state ->
            state.copy(
                approvals = state.approvals.map {
                    if (it.id == id) it.copy(status = status) else it
                }
            )
        }
        _state.value.approvals.firstOrNull { it.id == id }?.let { sync.pushApproval(it) }
        if (approve) {
            when (req.action) {
                "Hapus semua data" -> {
                    val notice = systemMessage("Semua tugas dan pesan dihapus atas persetujuan pemilik.")
                    mutate { state ->
                        state.copy(
                            tasks = emptyList(),
                            messages = listOf(notice)
                        )
                    }
                    sync.deleteAllTasksAndMessages(exceptId = notice.id)
                    sync.pushMessage(notice)
                }
                "Publikasi konten" -> postEmployeeMessage(
                    "emp_faris", "Faris",
                    "Publikasi disetujui — dicatat sebagai terbit (simulasi lokal). Tidak ada pengiriman nyata ke media sosial dari aplikasi ini."
                )
                else -> Unit
            }
        } else {
            postEmployeeMessage(
                "emp_ara", "Ara",
                "Permintaan \"${req.action}\" ditolak pemilik. Tidak ada tindakan yang dijalankan."
            )
        }
    }

    // ---------- Undangan & Muse eksternal ----------

    fun generateInvite(): Invite {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val code = (1..6).map { alphabet.random() }.joinToString("")
        val invite = Invite(
            id = UUID.randomUUID().toString(),
            code = code,
            tokenHash = sha256(code)
        )
        mutate { it.copy(invites = it.invites + invite) }
        // Yang dikirim ke server hanya hash-nya (lihat FirestoreSync).
        sync.pushInvite(invite)
        return invite
    }

    /**
     * Muse eksternal bergabung dengan kode undangan sekali pakai.
     * Validasi memakai HASH: hash dari kode yang dimasukkan dibandingkan
     * dengan tokenHash yang tersimpan — jadi undangan yang dibuat di
     * perangkat lain (yang kodenya tidak ada di perangkat ini) tetap
     * bisa dipakai. Berhasil hanya bila undangan belum dipakai, belum
     * dicabut, dan belum kedaluwarsa.
     * Muse eksternal hanya melihat tugas/pesan yang dibagikan
     * (sharedWithExternal = true).
     */
    fun joinWithCode(rawCode: String): Boolean {
        val code = rawCode.trim().uppercase()
        val now = System.currentTimeMillis()
        val invite = _state.value.invites.firstOrNull {
            sha256(code) == it.tokenHash && !it.used && !it.revoked && it.expiresAt > now
        } ?: return false
        val external = Employee(
            id = "ext_${invite.id.take(8)}",
            name = "Muse Tamu",
            role = "Muse Eksternal (Undangan)",
            kind = EmployeeKind.EXTERNAL,
            connection = ConnectionStatus.TERHUBUNG,
            lastSeenAt = now
        )
        val notice = systemMessage(
            "Muse eksternal bergabung lewat kode undangan. Ia hanya melihat tugas dan pesan yang dibagikan."
        )
        mutate { state ->
            state.copy(
                invites = state.invites.map {
                    if (it.id == invite.id) it.copy(used = true) else it
                },
                employees = state.employees + external,
                messages = state.messages + notice
            )
        }
        sync.pushEmployee(external)
        sync.pushInvite(invite.copy(used = true))
        sync.pushMessage(notice)
        // Heartbeat untuk Muse ini ditulis perangkat ini, tiap 1 menit.
        store.setTrackedPresenceIds(store.trackedPresenceIds() + external.id)
        sync.trackPresence(external.id, external.name)
        return true
    }

    fun revokeExternal(employeeId: String) {
        val inviteKey = employeeId.removePrefix("ext_")
        val notice = systemMessage("Akses Muse eksternal dicabut oleh pemilik.")
        presenceMap = presenceMap - employeeId
        mutate { state ->
            state.copy(
                employees = state.employees.map {
                    if (it.id == employeeId) it.copy(connection = ConnectionStatus.OFFLINE) else it
                },
                invites = state.invites.map {
                    if (it.id.startsWith(inviteKey)) it.copy(revoked = true) else it
                },
                messages = state.messages + notice
            )
        }
        _state.value.employees.firstOrNull { it.id == employeeId }?.let { sync.pushEmployee(it) }
        _state.value.invites.firstOrNull { it.id.startsWith(inviteKey) }?.let { sync.pushInvite(it) }
        sync.pushMessage(notice)
        store.setTrackedPresenceIds(store.trackedPresenceIds() - employeeId)
        sync.untrackPresence(employeeId)
        sync.removePresence(employeeId)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
