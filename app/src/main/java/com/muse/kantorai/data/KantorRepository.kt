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
 * Semua perubahan state disimpan ke file JSON lokal lewat [LocalStore].
 * Tidak ada panggilan jaringan apa pun di sini.
 */
class KantorRepository(context: Context) {
    private val store = LocalStore(context)
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(OfficeState(activated = store.isActivated()))
    val state: StateFlow<OfficeState> = _state.asStateFlow()

    private val _gateChecks = MutableStateFlow<List<SecurityCheckResult>>(emptyList())
    val gateChecks: StateFlow<List<SecurityCheckResult>> = _gateChecks.asStateFlow()

    init {
        scope.launch {
            store.loadState()?.let { saved ->
                _state.value = saved.copy(activated = store.isActivated())
            }
        }
    }

    private fun mutate(transform: (OfficeState) -> OfficeState) {
        _state.update(transform)
        val snapshot = _state.value
        scope.launch(Dispatchers.IO) { store.saveState(snapshot) }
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

    // ---------- Gerbang keamanan ----------

    fun runGateChecks() {
        _gateChecks.value = SecurityChecks.run(appContext, store, _state.value)
    }

    fun allGateChecksPassed(): Boolean =
        _gateChecks.value.isNotEmpty() && _gateChecks.value.all { it.passed }

    fun activate() {
        mutate {
            it.copy(
                activated = true,
                employees = SeedData.employees,
                messages = listOf(
                    systemMessage(
                        "Pemeriksaan keamanan instalasi lulus — pemilik mengaktifkan Kantor Muse. Selamat bekerja!"
                    )
                )
            )
        }
        store.setActivated(true)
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
        val id = UUID.randomUUID().toString()
        mutate { state ->
            state.copy(
                tasks = state.tasks + TaskItem(
                    id = id,
                    title = title,
                    kind = kind,
                    assigneeId = assigneeId,
                    status = TaskStatus.LAGI_KERJA,
                    campaign = campaign,
                    sharedWithExternal = true
                )
            )
        }
        return id
    }

    private fun completeTask(taskId: String, resultText: String) {
        mutate { state ->
            state.copy(
                tasks = state.tasks.map {
                    if (it.id == taskId) it.copy(status = TaskStatus.SELESAI, resultText = resultText) else it
                }
            )
        }
    }

    private fun setWork(employeeId: String, status: WorkStatus, currentTask: String?) {
        mutate { state ->
            state.copy(
                employees = state.employees.map {
                    if (it.id == employeeId) it.copy(workStatus = status, currentTask = currentTask) else it
                }
            )
        }
    }

    // ---------- Publikasi & persetujuan ----------

    private fun requestPublication() {
        val req = ApprovalRequest(
            id = UUID.randomUUID().toString(),
            action = "Publikasi konten",
            detail = "Menerbitkan konten kampanye terakhir ke media sosial (simulasi lokal — tidak benar-benar memposting)."
        )
        mutate { it.copy(approvals = it.approvals + req) }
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
        if (approve) {
            when (req.action) {
                "Hapus semua data" -> mutate { state ->
                    state.copy(
                        tasks = emptyList(),
                        messages = listOf(
                            systemMessage("Semua tugas dan pesan dihapus atas persetujuan pemilik.")
                        )
                    )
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
        return invite
    }

    /**
     * Simulasi bergabungnya Muse eksternal di perangkat ini: ia memasukkan
     * kode undangan sekali pakai. Berhasil hanya bila kode masih aktif.
     * Muse eksternal hanya melihat tugas/pesan yang dibagikan
     * (sharedWithExternal = true).
     */
    fun joinWithCode(rawCode: String): Boolean {
        val code = rawCode.trim().uppercase()
        val now = System.currentTimeMillis()
        val invite = _state.value.invites.firstOrNull {
            it.code == code && !it.used && !it.revoked && it.expiresAt > now
        } ?: return false
        val external = Employee(
            id = "ext_${invite.id.take(8)}",
            name = "Muse Tamu",
            role = "Muse Eksternal (Undangan)",
            kind = EmployeeKind.EXTERNAL,
            connection = ConnectionStatus.TERHUBUNG
        )
        mutate { state ->
            state.copy(
                invites = state.invites.map {
                    if (it.id == invite.id) it.copy(used = true) else it
                },
                employees = state.employees + external,
                messages = state.messages + systemMessage(
                    "Muse eksternal bergabung lewat kode undangan. Ia hanya melihat tugas dan pesan yang dibagikan."
                )
            )
        }
        return true
    }

    fun revokeExternal(employeeId: String) {
        val inviteKey = employeeId.removePrefix("ext_")
        mutate { state ->
            state.copy(
                employees = state.employees.map {
                    if (it.id == employeeId) it.copy(connection = ConnectionStatus.OFFLINE) else it
                },
                invites = state.invites.map {
                    if (it.id.startsWith(inviteKey)) it.copy(revoked = true) else it
                },
                messages = state.messages + systemMessage(
                    "Akses Muse eksternal dicabut oleh pemilik."
                )
            )
        }
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
