package com.muse.kantorai.data

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.muse.kantorai.KantorApp
import com.muse.kantorai.engine.CommandType
import com.muse.kantorai.engine.DirectorEngine
import com.muse.kantorai.notifications.NotificationHelper
import com.muse.kantorai.security.SecurityChecks
import com.muse.kantorai.work.TaskReminderWorker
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
import java.util.concurrent.TimeUnit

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
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // ---------- Multi-akun Creator ----------

    /** Daftar akun Creator (lokal per perangkat) + Creator aktif. */
    private val creatorStore = CreatorStore(appContext)
    private val _creators = MutableStateFlow<List<CreatorAccount>>(creatorStore.loadCreators())
    val creators: StateFlow<List<CreatorAccount>> = _creators.asStateFlow()
    private val _activeCreatorId = MutableStateFlow(creatorStore.activeCreatorId())
    val activeCreatorId: StateFlow<String> = _activeCreatorId.asStateFlow()

    /**
     * Penyimpanan + sinkronisasi mengikuti Creator aktif: tiap Creator
     * punya file JSON lokal sendiri dan dokumen kantor Firestore sendiri
     * ("kantor-muse" untuk Creator default, "kantor-muse-<id>" untuk
     * Creator lain). Diganti utuh saat berpindah Creator.
     */
    private var creatorId: String = _activeCreatorId.value
    private var store = LocalStore(appContext, creatorId)
    private var sync = FirestoreSync(this, FirestoreSync.officeIdFor(creatorId))
    private var syncStarted = false

    /** Koleksi yang sudah pernah di-seed/diisi dari server (anti hapus-ulang). */
    private val seeded = mutableSetOf<String>()

    /** Peta presence terakhir: employeeId -> lastSeenAt (dari Firestore). */
    private var presenceMap: Map<String, Long> = emptyMap()

    /** Apakah dokumen kantor di server sudah menandai activated. */
    private var remoteActivated = false

    private val _state = MutableStateFlow(OfficeState(activated = store.isActivated()))
    val state: StateFlow<OfficeState> = _state.asStateFlow()

    /**
     * Setup pemilik baru diperlukan (v1.1.5): perangkat ini belum pernah
     * aktivasi DAN belum pernah menyelesaikan setup pemilik. Selama true,
     * sinkronisasi ke kantor default ("kantor-muse" = kantor Mat) TIDAK
     * dimulai — kantor itu tidak pernah disentuh sebelum pemilik membuat
     * kantornya sendiri. Perangkat yang sudah aktivasi (termasuk HP Mat)
     * selalu false di sini, jadi tidak diganggu. Dibedakan lewat flag
     * aktivasi yang sudah ada di perangkat ini, BUKAN lewat ada/tidaknya
     * data Creator.
     */
    private val _setupNeeded =
        MutableStateFlow(!store.isActivated() && !store.isOwnerSetupDone())
    val setupNeeded: StateFlow<Boolean> = _setupNeeded.asStateFlow()

    private val _gateChecks = MutableStateFlow<List<SecurityCheckResult>>(emptyList())
    val gateChecks: StateFlow<List<SecurityCheckResult>> = _gateChecks.asStateFlow()

    private val _reports = MutableStateFlow<List<DailyReport>>(emptyList())
    val reports: StateFlow<List<DailyReport>> = _reports.asStateFlow()

    // ---------- Notifikasi: anti-spam ----------

    /** ID pesan yang dibuat perangkat ini sendiri (jangan dinotifikasi). */
    private val ownMessageIds = mutableSetOf<String>()

    /** ID pesan yang sudah pernah dinotifikasi. */
    private val notifiedMessageIds = mutableSetOf<String>()

    /** Status tugas terakhir yang terlihat (untuk deteksi selesai). */
    private val seenTaskStatus = mutableMapOf<String, TaskStatus>()

    /** ID tugas yang diselesaikan perangkat ini sendiri. */
    private val locallyCompletedIds = mutableSetOf<String>()

    /** Panggilan onMessages/onTasks pertama: hanya tandai, jangan beri tahu. */
    private var notificationsPrimed = false

    /**
     * Kampanye yang sedang dijeda karena obrolan sukarela mati:
     * (nama produk, langkah berikutnya: 1 = artikel, 2 = caption).
     * Dilanjutkan bila pemilik mengetik "lanjut" atau mengaktifkan
     * lagi obrolan sukarela.
     */
    private var pendingCampaign: Pair<String, Int>? = null

    init {
        scope.launch {
            val saved = store.loadState()
            if (saved != null) {
                _state.value = migrateAccounts(saved).copy(activated = store.isActivated())
                // Dorong hasil migrasi ke server (karyawan akun baru +
                // hapus entri legacy emp_muse bila masih ada di server).
                ensureAccountEmployees(_state.value.accounts)
            }
            _reports.value = store.loadReports()
            // Sinkronisasi jalan sejak awal (bahkan sebelum gerbang): masuk
            // anonim tidak memakai data pribadi apa pun.
            // KECUALI bila setup pemilik baru masih diperlukan (v1.1.5):
            // kantor default "kantor-muse" adalah kantor Mat — jangan
            // pernah menyentuh atau mengunduhnya sebelum pemilik membuat
            // kantornya sendiri.
            if (!_setupNeeded.value) startSync()
        }
    }

    /**
     * Migrasi data lama (v1.1.0/1.1.1): karyawan "emp_muse" diubah menjadi
     * akun Muse pertama ("Muse Utama"), supaya tiap akun punya entri
     * karyawan sendiri (acc_<id>). Data baru tidak tersentuh.
     */
    private fun migrateAccounts(saved: OfficeState): OfficeState {
        if (saved.accounts.isNotEmpty()) return saved
        val muse = saved.employees.firstOrNull { it.id == "emp_muse" }
        val account = MuseAccount(
            id = "acc_utama",
            name = if (muse != null && muse.name.isNotBlank()) muse.name else "Muse Utama",
            role = muse?.role ?: "Asisten Pribadi Pemilik",
            color = 0xFFD4AF37L
        )
        val employees = if (muse != null) {
            saved.employees.map {
                if (it.id == "emp_muse") it.copy(id = "acc_${account.id}", name = account.name, role = account.role)
                else it
            }
        } else {
            saved.employees
        }
        return saved.copy(
            accounts = listOf(account),
            activeAccountId = account.id,
            employees = employees
        )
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
        ownMessageIds.add(message.id)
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

    /** Akun Muse yang sedang aktif (null bila belum ada akun). */
    fun activeAccount(): MuseAccount? =
        _state.value.accounts.firstOrNull { it.id == _state.value.activeAccountId }
            ?: _state.value.accounts.firstOrNull()

    /** ID karyawan untuk akun Muse aktif (dipakai sebagai pengirim pesan). */
    private fun museEmployeeId(): String =
        activeAccount()?.let { "acc_${it.id}" } ?: "emp_muse"

    /** Nama akun Muse aktif (dipakai sebagai nama pengirim pesan). */
    private fun museName(): String = activeAccount()?.name ?: "Muse"

    // ---------- RemoteSink: data yang datang dari Firestore ----------

    override fun onEmployees(remote: List<Employee>) {
        val local = _state.value.employees
        if (remote.isEmpty() && local.isNotEmpty() && seeded.add("employees")) {
            local.forEach { sync.pushEmployee(it) }
            return
        }
        if (remote.isNotEmpty()) seeded.add("employees")
        val merged = applyRoomOrder(applyPresence(remote), _state.value.roomOrder)
        if (merged != local) mutate { it.copy(employees = merged) }
    }

    override fun onTasks(remote: List<TaskItem>) {
        val local = _state.value.tasks
        if (remote.isEmpty() && local.isNotEmpty() && seeded.add("tasks")) {
            local.forEach { sync.pushTask(it) }
            return
        }
        if (remote.isNotEmpty()) seeded.add("tasks")
        if (!notificationsPrimed) {
            remote.forEach { seenTaskStatus[it.id] = it.status }
        } else if (remote != local) {
            remote.forEach { task ->
                val prev = seenTaskStatus[task.id]
                if (task.status == TaskStatus.SELESAI && prev != TaskStatus.SELESAI &&
                    task.id !in locallyCompletedIds
                ) {
                    notifyIfBackground(
                        "Tugas selesai",
                        task.title,
                        NotificationHelper.TARGET_OFFICE,
                        task.id.hashCode()
                    )
                }
                seenTaskStatus[task.id] = task.status
            }
        }
        if (remote != local) mutate { it.copy(tasks = remote) }
    }

    override fun onMessages(remote: List<ChatMessage>) {
        val local = _state.value.messages
        if (remote.isEmpty() && local.isNotEmpty() && seeded.add("messages")) {
            local.forEach { sync.pushMessage(it) }
            return
        }
        if (remote.isNotEmpty()) seeded.add("messages")
        if (!notificationsPrimed) {
            remote.forEach { notifiedMessageIds.add(it.id) }
            notificationsPrimed = true
        } else if (remote != local) {
            remote.forEach { message ->
                if (message.id !in notifiedMessageIds &&
                    message.id !in ownMessageIds && !message.isSystem
                ) {
                    notifiedMessageIds.add(message.id)
                    notifyIfBackground(
                        "Pesan baru dari ${message.senderName}",
                        message.text.take(120),
                        NotificationHelper.TARGET_CHAT,
                        message.id.hashCode()
                    )
                }
            }
            if (notifiedMessageIds.size > 500) notifiedMessageIds.clear()
        }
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

    override fun onAccounts(remote: List<MuseAccount>) {
        val local = _state.value.accounts
        if (remote.isEmpty() && local.isNotEmpty() && seeded.add("accounts")) {
            local.forEach { sync.pushAccount(it) }
            return
        }
        if (remote.isNotEmpty()) seeded.add("accounts")
        if (remote != local) {
            mutate { it.copy(accounts = remote) }
            ensureAccountEmployees(remote)
        }
    }

    override fun onOfficeSettings(obrolanSukarela: Boolean?, activeAccountId: String?, roomOrder: List<String>?) {
        val current = _state.value
        var changed = false
        var next = current
        if (obrolanSukarela != null && obrolanSukarela != current.obrolanSukarela) {
            next = next.copy(obrolanSukarela = obrolanSukarela)
            changed = true
        }
        if (activeAccountId != null && activeAccountId != current.activeAccountId) {
            next = next.copy(activeAccountId = activeAccountId)
            changed = true
        }
        if (roomOrder != null && roomOrder != current.roomOrder) {
            next = next.copy(
                roomOrder = roomOrder,
                employees = applyRoomOrder(next.employees, roomOrder)
            )
            changed = true
        }
        if (changed) mutate { next }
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

    /**
     * Susun karyawan mengikuti urutan ruangan pemilik (roomOrder).
     * ID yang tidak ada di roomOrder (karyawan baru) diletakkan di
     * akhir dengan urutan aslinya. Urutan kosong = urutan bawaan.
     */
    private fun applyRoomOrder(employees: List<Employee>, roomOrder: List<String>): List<Employee> {
        if (roomOrder.isEmpty()) return employees
        val rank = roomOrder.withIndex().associate { it.value to it.index }
        return employees.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
    }

    /**
     * Notifikasi hanya bila aplikasi sedang di latar belakang — kalau
     * pemilik sedang memakai aplikasi, ia sudah melihat peristiwanya.
     */
    private fun notifyIfBackground(title: String, body: String, target: String, id: Int) {
        if (KantorApp.isAppForeground) return
        NotificationHelper.show(appContext, title, body, target, id)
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
            val defaultAccount = MuseAccount(
                id = "acc_utama",
                name = "Muse Utama",
                role = "Asisten Pribadi Pemilik",
                color = 0xFFD4AF37L
            )
            val employees = SeedData.employees
                .filter { it.id != "emp_muse" } + Employee(
                id = "acc_${defaultAccount.id}",
                name = defaultAccount.name,
                role = defaultAccount.role,
                kind = EmployeeKind.INTERNAL,
                connection = ConnectionStatus.SIAP_INTERNAL
            )
            mutate {
                it.copy(
                    activated = true,
                    employees = employees,
                    messages = listOf(activationMessage),
                    accounts = listOf(defaultAccount),
                    activeAccountId = defaultAccount.id
                )
            }
            store.setActivated(true)
            sync.pushOffice(true)
            sync.pushAccount(defaultAccount)
            employees.forEach { sync.pushEmployee(it) }
            sync.pushMessage(activationMessage)
        }
        startSync()
    }

    // ---------- Pengaturan kantor: obrolan sukarela ----------

    /**
     * Ubah toggle obrolan sukarela antar-Muse (hanya pemilik).
     * Disimpan lokal dan disinkron ke dokumen kantor supaya berlaku
     * di semua perangkat. Bila diaktifkan saat ada kampanye yang dijeda,
     * kampanye dilanjutkan otomatis. Tindakan sensitif dan publikasi
     * TIDAK terpengaruh — tetap wajib persetujuan pemilik.
     */
    fun setObrolanSukarela(enabled: Boolean) {
        if (_state.value.obrolanSukarela == enabled) return
        mutate { it.copy(obrolanSukarela = enabled) }
        sync.pushOfficeSettings(obrolanSukarela = enabled)
        postMessage(
            systemMessage(
                if (enabled) "Pemilik mengaktifkan obrolan sukarela antar-Muse."
                else "Pemilik mematikan obrolan sukarela antar-Muse — balasan antar-Muse kini menunggu perintah pemilik."
            )
        )
        if (enabled) {
            pendingCampaign?.let { (product, step) ->
                pendingCampaign = null
                runCampaign(product, step)
            }
        }
    }

    /**
     * Tukar posisi dua ruangan di Denah Kantor (tekan-lama lalu seret).
     * Urutan baru disimpan lokal (Gson) dan disinkron ke dokumen kantor
     * Firestore sebagai roomOrder, supaya tetap begitu setelah aplikasi
     * ditutup dan sama di semua perangkat. Karyawan yang tidak ada di
     * urutan (baru bergabung) tetap di akhir.
     */
    fun moveRoom(fromEmployeeId: String, toEmployeeId: String) {
        if (fromEmployeeId == toEmployeeId) return
        val current = _state.value
        val ids = current.employees.map { it.id }
        val fromIndex = ids.indexOf(fromEmployeeId)
        val toIndex = ids.indexOf(toEmployeeId)
        if (fromIndex < 0 || toIndex < 0) return
        val order = (current.roomOrder.takeIf { it.isNotEmpty() } ?: ids).toMutableList()
        // Pastikan kedua ID ada di urutan (karyawan baru mungkin belum).
        if (fromEmployeeId !in order) order.add(fromEmployeeId)
        if (toEmployeeId !in order) order.add(toEmployeeId)
        val fromPos = order.indexOf(fromEmployeeId)
        val toPos = order.indexOf(toEmployeeId)
        order[fromPos] = toEmployeeId
        order[toPos] = fromEmployeeId
        val reordered = applyRoomOrder(current.employees, order)
        mutate { it.copy(employees = reordered, roomOrder = order) }
        sync.pushOfficeSettings(roomOrder = order)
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
        // "Lanjut" melanjutkan kampanye yang dijeda (obrolan sukarela mati).
        if (clean.lowercase().contains("lanjut") && pendingCampaign != null) {
            val (product, step) = pendingCampaign!!
            pendingCampaign = null
            runCampaign(product, step)
            return
        }
        when (DirectorEngine.classify(clean)) {
            CommandType.KAMPANYE -> {
                pendingCampaign = null
                runCampaign(DirectorEngine.extractProduct(clean), 0)
            }
            CommandType.PUBLIKASI -> requestPublication()
            CommandType.SAPAAN -> postEmployeeMessage(
                museEmployeeId(), museName(), DirectorEngine.directReply(clean)
            )
            CommandType.UMUM -> {
                val mentioned = DirectorEngine.mentionedEmployees(clean)
                val target = if (mentioned.contains("Muse")) {
                    _state.value.employees.firstOrNull { it.id == museEmployeeId() }
                } else {
                    mentioned.firstOrNull()?.let { name ->
                        _state.value.employees.firstOrNull { it.name == name }
                    }
                }
                if (target != null) {
                    postEmployeeMessage(
                        target.id,
                        target.name,
                        "Siap, ${SeedData.OWNER_NAME}. Saya terima pesannya — saya cek dulu, nanti saya laporkan di sini."
                    )
                } else {
                    postEmployeeMessage(
                        museEmployeeId(), museName(), DirectorEngine.directReply(clean)
                    )
                }
            }
        }
    }

    /**
     * Rantai kampanye: riset (Citra) → artikel (Damar) → caption (Faris),
     * dengan estafet, mention @nama, dan masukan silang yang terlihat di chat.
     * Draf dibuat di perangkat (template lokal) lalu disinkron ke Firestore.
     *
     * Bila obrolan sukarela MATI, rantai berhenti di tiap langkah dan
     * menunggu pemilik mengetik "lanjut" — balasan antar-Muse tidak jalan
     * sendiri. Bila ON, rantai jalan penuh otomatis.
     */
    private fun runCampaign(product: String, fromStep: Int) {
        scope.launch {
            if (fromStep <= 0) {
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

                if (!_state.value.obrolanSukarela) {
                    pauseCampaign(product, 1, "artikel")
                    return@launch
                }
            }

            if (fromStep <= 1) {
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

                if (!_state.value.obrolanSukarela) {
                    pauseCampaign(product, 2, "caption")
                    return@launch
                }
            }

            if (fromStep <= 2) {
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
    }

    private fun pauseCampaign(product: String, nextStep: Int, nextLabel: String) {
        pendingCampaign = product to nextStep
        postEmployeeMessage(
            "emp_ara", "Ara",
            "Langkah selesai. Obrolan sukarela sedang mati, jadi saya tunggu perintah kamu — ketik \"lanjut\" kalau mau dilanjutkan ke $nextLabel."
        )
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

    /**
     * Tugas manual dari pemilik (dengan jadwal bila diisi). Tugas dibuat
     * dengan status Menunggu; pengingat dijadwalkan bila ada dueAt.
     */
    fun addManualTask(title: String, assigneeId: String, dueAt: Long?): TaskItem {
        val item = TaskItem(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            kind = TaskKind.UMUM,
            assigneeId = assigneeId,
            status = TaskStatus.MENUNGGU,
            sharedWithExternal = true,
            dueAt = dueAt
        )
        mutate { state -> state.copy(tasks = state.tasks + item) }
        sync.pushTask(item)
        scheduleReminder(item)
        return item
    }

    /** Jadwalkan pengingat tugas (WorkManager — tetap jalan saat aplikasi tutup). */
    private fun scheduleReminder(task: TaskItem) {
        val dueAt = task.dueAt ?: return
        val delayMs = dueAt - System.currentTimeMillis()
        if (delayMs <= 0) return
        val request = OneTimeWorkRequestBuilder<TaskReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    "taskId" to task.id,
                    "title" to task.title
                )
            )
            .addTag("task_reminder")
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            "reminder_${task.id}",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun completeTask(taskId: String, resultText: String) {
        locallyCompletedIds.add(taskId)
        mutate { state ->
            state.copy(
                tasks = state.tasks.map {
                    if (it.id == taskId) it.copy(
                        status = TaskStatus.SELESAI,
                        resultText = resultText,
                        completedAt = System.currentTimeMillis()
                    ) else it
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

    // ---------- Multi-akun Muse ----------

    /**
     * Pastikan tiap akun punya entri karyawan "acc_<id>" dan hapus entri
     * akun yang sudah tidak ada. Dipanggil saat daftar akun berubah
     * (dari perangkat ini atau dari server).
     */
    private fun ensureAccountEmployees(accounts: List<MuseAccount>) {
        val current = _state.value.employees
        val desiredIds = accounts.map { "acc_${it.id}" }.toSet()
        val toAdd = accounts.filter { acc ->
            current.none { it.id == "acc_${acc.id}" }
        }.map { acc ->
            Employee(
                id = "acc_${acc.id}",
                name = acc.name,
                role = acc.role,
                kind = EmployeeKind.INTERNAL,
                connection = ConnectionStatus.SIAP_INTERNAL
            )
        }
        // Entri akun yang sudah tidak ada + entri legacy "emp_muse"
        // (masih ada di server dari versi lama) dibersihkan bila akun sudah ada.
        val toRemove = current.filter {
            (it.id.startsWith("acc_") && it.id !in desiredIds) ||
                (it.id == "emp_muse" && accounts.isNotEmpty())
        }
        if (toAdd.isEmpty() && toRemove.isEmpty()) return
        mutate { state ->
            state.copy(
                employees = state.employees.filter { it !in toRemove } + toAdd
            )
        }
        toAdd.forEach { sync.pushEmployee(it) }
        toRemove.forEach { sync.deleteEmployee(it.id) }
    }

    /** Tambah akun Muse baru (nama + peran + warna). Akun baru tidak aktif otomatis. */
    fun addAccount(name: String, role: String, color: Long): MuseAccount {
        val account = MuseAccount(
            id = "acc_" + UUID.randomUUID().toString().take(8),
            name = name.trim().ifBlank { "Muse" },
            role = role.trim().ifBlank { "Asisten Pribadi Pemilik" },
            color = color
        )
        mutate { it.copy(accounts = it.accounts + account) }
        sync.pushAccount(account)
        ensureAccountEmployees(_state.value.accounts)
        return account
    }

    /**
     * Berpindah ke akun lain. Akun aktif adalah identitas yang dipakai
     * saat membuat tugas/pesan; entri karyawannya ditandai terakhir
     * terlihat sekarang.
     */
    fun switchAccount(accountId: String) {
        val account = _state.value.accounts.firstOrNull { it.id == accountId } ?: return
        if (_state.value.activeAccountId == accountId) return
        mutate { it.copy(activeAccountId = accountId) }
        sync.pushOfficeSettings(activeAccountId = accountId)
        val employeeId = "acc_${account.id}"
        mutate { state ->
            state.copy(
                employees = state.employees.map {
                    if (it.id == employeeId) it.copy(lastSeenAt = System.currentTimeMillis()) else it
                }
            )
        }
        _state.value.employees.firstOrNull { it.id == employeeId }?.let { sync.pushEmployee(it) }
        postMessage(systemMessage("Akun aktif diganti ke ${account.name}."))
    }

    /**
     * Hapus akun. Tidak boleh menghapus akun terakhir atau akun yang
     * sedang aktif (pindah dulu ke akun lain bila mau menghapusnya).
     */
    fun deleteAccount(accountId: String) {
        val accounts = _state.value.accounts
        if (accounts.size <= 1) return
        if (accountId == _state.value.activeAccountId) return
        val account = accounts.firstOrNull { it.id == accountId } ?: return
        mutate { it.copy(accounts = it.accounts - account) }
        sync.deleteAccount(accountId)
        ensureAccountEmployees(_state.value.accounts)
        postMessage(systemMessage("Akun ${account.name} dihapus."))
    }

    // ---------- Multi-akun Creator ----------

    /** Tambah akun Creator baru (nama → slug stabil sebagai ID). */
    fun addCreator(name: String): CreatorAccount? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        var slug = creatorStore.slugFor(clean)
        val existing = _creators.value
        if (existing.any { it.id == slug }) {
            var n = 2
            while (existing.any { it.id == "$slug-$n" }) n++
            slug = "$slug-$n"
        }
        val creator = CreatorAccount(id = slug, name = clean)
        val updated = existing + creator
        _creators.value = updated
        creatorStore.saveCreators(updated, creatorId)
        return creator
    }

    /**
     * Pindah penyimpanan + sinkronisasi ke Creator lain (bagian sinkron
     * dari [switchCreator]). Mengembalikan false bila ID tidak valid atau
     * sudah aktif. TIDAK memuat state lama dan TIDAK membersihkan hasil
     * gerbang keamanan — pemanggil yang menentukan itu.
     */
    private fun resetToCreator(newCreatorId: String): Boolean {
        if (newCreatorId == creatorId) return false
        if (_creators.value.none { it.id == newCreatorId }) return false
        sync.stop()
        syncStarted = false
        seeded.clear()
        presenceMap = emptyMap()
        notificationsPrimed = false
        ownMessageIds.clear()
        notifiedMessageIds.clear()
        seenTaskStatus.clear()
        locallyCompletedIds.clear()
        pendingCampaign = null
        remoteActivated = false
        creatorId = newCreatorId
        _activeCreatorId.value = newCreatorId
        creatorStore.saveCreators(_creators.value, newCreatorId)
        store = LocalStore(appContext, creatorId)
        sync = FirestoreSync(this, FirestoreSync.officeIdFor(creatorId))
        return true
    }

    /**
     * Berpindah ke akun Creator lain. Kantor yang lama ditutup
     * (listener + heartbeat dihentikan, state di-reset), lalu kantor
     * Creator baru dimuat dari file lokalnya dan disinkron ke dokumen
     * Firestore-nya sendiri. Kantor lama tidak terhapus.
     */
    fun switchCreator(newCreatorId: String) {
        if (!resetToCreator(newCreatorId)) return
        _gateChecks.value = emptyList()
        scope.launch {
            val saved = store.loadState()
            if (saved != null) {
                _state.value = migrateAccounts(saved).copy(activated = store.isActivated())
                ensureAccountEmployees(_state.value.accounts)
            } else {
                _state.value = OfficeState(activated = store.isActivated())
            }
            _reports.value = store.loadReports()
            startSync()
        }
    }

    /**
     * Setup pemilik baru (v1.1.5) — dipanggil SETELAH gerbang keamanan
     * lolos dan SEBELUM aktivasi. Membuat akun Creator dari nama pemilik
     * (slug dari nama) sehingga kantornya menjadi "kantor-muse-<slug>" —
     * kantor sendiri yang terpisah dari kantor Mat. Lalu langsung
     * mengaktifkan kantor baru itu: seed karyawan default dll. masuk ke
     * kantor baru, bukan ke kantor Mat. Menandai setup selesai supaya
     * layar ini tidak pernah muncul lagi di perangkat ini.
     * Hasil gerbang TIDAK dibersihkan (baru saja lolos, tidak perlu
     * diulang). Mengembalikan false bila nama kosong atau setup tidak
     * diperlukan (perangkat sudah aktivasi / sudah setup).
     */
    fun completeOwnerSetup(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        if (!_setupNeeded.value) return false
        val creator = addCreator(clean) ?: return false
        // Kantor baru pasti kosong (belum ada file lokal / dokumen
        // server), jadi pindah tanpa memuat state lama.
        if (!resetToCreator(creator.id)) return false
        _state.value = OfficeState(activated = false)
        _reports.value = emptyList()
        store.setOwnerSetupDone()
        _setupNeeded.value = false
        activate()
        return true
    }

    /**
     * Hapus akun Creator. Tidak boleh menghapus akun terakhir atau akun
     * yang sedang aktif. Kantornya tidak dihapus (file lokal + data
     * Firestore tetap ada) — hanya akunnya yang hilang dari daftar.
     */
    fun deleteCreator(id: String) {
        val list = _creators.value
        if (list.size <= 1) return
        if (id == creatorId) return
        val creator = list.firstOrNull { it.id == id } ?: return
        val updated = list - creator
        _creators.value = updated
        creatorStore.saveCreators(updated, creatorId)
    }

    // ---------- Agen kustom (wizard tambah agen) ----------

    /** Buat agen AI baru sebagai karyawan kantor (disinkron ke Firestore). */
    fun addCustomAgent(name: String, role: String, skills: List<String>): Employee {
        val agent = Employee(
            id = "agent_" + UUID.randomUUID().toString().take(8),
            name = name.trim().ifBlank { "Agen Baru" },
            role = role.trim().ifBlank { "Agen AI" },
            kind = EmployeeKind.INTERNAL,
            connection = ConnectionStatus.SIAP_INTERNAL,
            skills = skills.map { it.trim() }.filter { it.isNotEmpty() }
        )
        mutate { it.copy(employees = it.employees + agent) }
        sync.pushEmployee(agent)
        return agent
    }

    /** Hapus agen kustom (hanya agen dari wizard, id "agent_..."). */
    fun deleteCustomAgent(employeeId: String) {
        if (!employeeId.startsWith("agent_")) return
        val agent = _state.value.employees.firstOrNull { it.id == employeeId } ?: return
        mutate { it.copy(employees = it.employees - agent) }
        sync.deleteEmployee(employeeId)
    }

    /** Ubah daftar skill karyawan (lewat wizard/edit). */
    fun updateEmployeeSkills(employeeId: String, skills: List<String>) {
        val clean = skills.map { it.trim() }.filter { it.isNotEmpty() }
        mutate { state ->
            state.copy(
                employees = state.employees.map {
                    if (it.id == employeeId) it.copy(skills = clean) else it
                }
            )
        }
        _state.value.employees.firstOrNull { it.id == employeeId }?.let { sync.pushEmployee(it) }
    }

    /** Ubah batas tugas harian karyawan (1–50). */
    fun updateDailyLimit(employeeId: String, limit: Int) {
        val clamped = limit.coerceIn(1, 50)
        mutate { state ->
            state.copy(
                employees = state.employees.map {
                    if (it.id == employeeId) it.copy(dailyLimit = clamped) else it
                }
            )
        }
        _state.value.employees.firstOrNull { it.id == employeeId }?.let { sync.pushEmployee(it) }
    }

    // ---------- Berbagi file (server file VPS) ----------

    /** Daftar file kantor dari server (diperbarui lewat [refreshFiles]). */
    private val _files = MutableStateFlow<List<KantorFile>>(emptyList())
    val files: StateFlow<List<KantorFile>> = _files.asStateFlow()

    /** Muat ulang daftar file kantor dari server file VPS. */
    fun refreshFiles() {
        scope.launch {
            KantorFileService.listFiles().onSuccess { _files.value = it }
        }
    }

    /**
     * Kirim pesan chat yang membawa lampiran file. Pengirimnya pemilik
     * (akun aktif). Teks pesan berisi nama file supaya notifikasi dan
     * perangkat lama (tanpa lampiran) tetap bisa membaca maksudnya.
     */
    fun sendAttachmentMessage(attachment: FileAttachment) {
        val sender = activeAccount()
        postMessage(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                senderId = SeedData.OWNER_ID,
                senderName = sender?.name ?: SeedData.OWNER_NAME,
                text = "📎 ${attachment.name}",
                attachment = attachment.copy(senderName = sender?.name ?: SeedData.OWNER_NAME)
            )
        )
        refreshFiles()
    }

    /**
     * Hapus file di server. Di aplikasi ini yang memakai aplikasi adalah
     * pemilik (dan akun-akun Muse miliknya) — jadi penghapusan hanya
     * dilakukan dari layar File milik pemilik.
     */
    fun deleteServerFile(fileId: String) {
        scope.launch {
            KantorFileService.deleteFile(fileId).onSuccess {
                _files.value = _files.value.filter { it.id != fileId }
            }
        }
    }

    // ---------- Laporan harian ----------

    /** Susun laporan hari ini dari state saat ini dan simpan. */
    fun generateDailyReport(): DailyReport {
        val report = DailyReportBuilder.build(_state.value)
        scope.launch {
            store.saveReport(report)
            _reports.value = store.loadReports()
        }
        return report
    }

    fun refreshReports() {
        scope.launch { _reports.value = store.loadReports() }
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
