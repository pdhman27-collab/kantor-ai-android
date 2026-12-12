package com.muse.kantorai.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.muse.kantorai.data.CreatorAccount
import com.muse.kantorai.data.DailyReport
import com.muse.kantorai.data.Employee
import com.muse.kantorai.data.FileAttachment
import com.muse.kantorai.data.Invite
import com.muse.kantorai.data.KantorFile
import com.muse.kantorai.data.KantorFileService
import com.muse.kantorai.data.KantorRepository
import com.muse.kantorai.data.MuseAccount
import com.muse.kantorai.data.OfficeState
import com.muse.kantorai.data.SecurityCheckResult
import com.muse.kantorai.data.TaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Status upload file ke server file kantor. */
sealed interface FileUploadState {
    object Idle : FileUploadState
    object Uploading : FileUploadState
    data class Error(val message: String) : FileUploadState
}

class KantorViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = KantorRepository(application)

    val state: StateFlow<OfficeState> = repo.state
    val gateChecks: StateFlow<List<SecurityCheckResult>> = repo.gateChecks
    val reports: StateFlow<List<DailyReport>> = repo.reports
    val creators: StateFlow<List<CreatorAccount>> = repo.creators
    val activeCreatorId: StateFlow<String> = repo.activeCreatorId

    // ---------- Berbagi file (server file VPS) ----------

    /** True bila token server file tersedia di build ini (CI). */
    val fileSharingEnabled: Boolean = KantorFileService.isEnabled

    val files: StateFlow<List<KantorFile>> = repo.files

    private val _uploadState = MutableStateFlow<FileUploadState>(FileUploadState.Idle)
    val uploadState: StateFlow<FileUploadState> = _uploadState.asStateFlow()

    private val voiceRecorder = VoiceRecorder(application)
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    fun refreshFiles() = repo.refreshFiles()

    fun deleteFile(fileId: String) = repo.deleteServerFile(fileId)

    fun clearUploadError() {
        if (_uploadState.value is FileUploadState.Error) _uploadState.value = FileUploadState.Idle
    }

    /**
     * Upload file yang dipilih dari pemilih file sistem, lalu kirim
     * sebagai pesan chat berlampiran. Nama/ukuran/MIME dibaca dari
     * ContentResolver; file di atas 25 MB ditolak sebelum diupload.
     */
    fun sharePickedFile(uri: Uri) {
        if (!fileSharingEnabled) return
        viewModelScope.launch {
            _uploadState.value = FileUploadState.Uploading
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    var name = "file"
                    var size: Long = -1
                    resolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (cursor.moveToFirst()) {
                            if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                            if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                        }
                    }
                    val mime = resolver.getType(uri) ?: "application/octet-stream"
                    if (size > KantorFileService.MAX_FILE_BYTES) {
                        throw IllegalStateException(
                            "File terlalu besar (maks 25 MB per file)."
                        )
                    }
                    // Baca dengan batas: jangan biarkan file raksasa
                    // menghabiskan memori bila ukurannya tidak terlapor.
                    val bytes = ByteArrayOutputStream().also { out ->
                        resolver.openInputStream(uri)?.use { input ->
                            val buf = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > KantorFileService.MAX_FILE_BYTES) {
                                    throw IllegalStateException(
                                        "File terlalu besar (maks 25 MB per file)."
                                    )
                                }
                                out.write(buf, 0, n)
                            }
                        } ?: throw IllegalStateException("File tidak bisa dibaca.")
                    }.toByteArray()
                    val uploaded = KantorFileService.upload(bytes, name, mime).getOrThrow()
                    FileAttachment(
                        id = uploaded.id,
                        name = uploaded.name,
                        mime = mime,
                        size = uploaded.size,
                        kind = KantorFileService.kindFor(mime, name)
                    )
                }
            }
            result.onSuccess { attachment ->
                repo.sendAttachmentMessage(attachment)
                _uploadState.value = FileUploadState.Idle
            }.onFailure { e ->
                _uploadState.value = FileUploadState.Error(
                    e.message ?: "Upload gagal."
                )
            }
        }
    }

    /** Mulai merekam voice note (izin RECORD_AUDIO sudah diberikan UI). */
    fun startVoiceRecording() {
        if (!fileSharingEnabled) return
        if (voiceRecorder.start()) _isRecording.value = true
    }

    /** Berhenti merekam lalu upload voice note sebagai pesan suara. */
    fun stopVoiceRecordingAndSend() {
        if (!_isRecording.value) return
        _isRecording.value = false
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { voiceRecorder.stop() } ?: return@launch
            _uploadState.value = FileUploadState.Uploading
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = file.readBytes()
                    val uploaded = KantorFileService.upload(
                        bytes,
                        "voice-note-${System.currentTimeMillis()}.m4a",
                        "audio/mp4"
                    ).getOrThrow()
                    uploaded.copy(kind = com.muse.kantorai.data.FileKind.VOICE)
                }
            }
            result.onSuccess { attachment ->
                repo.sendAttachmentMessage(attachment)
                _uploadState.value = FileUploadState.Idle
            }.onFailure { e ->
                _uploadState.value = FileUploadState.Error(
                    e.message ?: "Upload voice note gagal."
                )
            }
            file.delete()
        }
    }

    /** Batalkan rekaman voice note (tanpa mengirim). */
    fun cancelVoiceRecording() {
        _isRecording.value = false
        voiceRecorder.cancel()
    }

    fun runGateChecks() = repo.runGateChecks()

    fun gateChecksPassed(): Boolean = repo.allGateChecksPassed()

    fun activate() = repo.activate()

    /** True bila perangkat ini belum pernah menyiapkan kantor sendiri (v1.1.5). */
    val setupNeeded: StateFlow<Boolean> = repo.setupNeeded

    private val _setupRequested = MutableStateFlow(false)
    val setupRequested: StateFlow<Boolean> = _setupRequested.asStateFlow()

    /** Minta tampilkan layar "Siapkan Kantormu" (setelah gerbang lolos). */
    fun requestOwnerSetup() { _setupRequested.value = true }

    /**
     * Selesaikan setup pemilik baru (nama wajib) + aktifkan kantornya
     * sendiri. Mengembalikan false bila nama kosong / setup tidak diperlukan.
     */
    fun completeOwnerSetup(name: String): Boolean {
        val ok = repo.completeOwnerSetup(name)
        if (ok) _setupRequested.value = false
        return ok
    }

    fun sendMessage(text: String) = repo.sendOwnerMessage(text)

    fun generateInvite(): Invite = repo.generateInvite()

    fun joinWithCode(code: String): Boolean = repo.joinWithCode(code)

    fun revokeExternal(employeeId: String) = repo.revokeExternal(employeeId)

    fun requestSensitiveAction(action: String, detail: String) =
        repo.requestSensitiveAction(action, detail)

    fun decideApproval(id: String, approve: Boolean) = repo.decideApproval(id, approve)

    fun setObrolanSukarela(enabled: Boolean) = repo.setObrolanSukarela(enabled)

    /** Tukar posisi dua ruangan di Denah Kantor (tekan-lama lalu seret). */
    fun moveRoom(fromEmployeeId: String, toEmployeeId: String) =
        repo.moveRoom(fromEmployeeId, toEmployeeId)

    fun addManualTask(title: String, assigneeId: String, dueAt: Long?): TaskItem =
        repo.addManualTask(title, assigneeId, dueAt)

    fun activeAccount(): MuseAccount? = repo.activeAccount()

    fun addAccount(name: String, role: String, color: Long): MuseAccount =
        repo.addAccount(name, role, color)

    fun switchAccount(accountId: String) = repo.switchAccount(accountId)

    fun deleteAccount(accountId: String) = repo.deleteAccount(accountId)

    fun generateDailyReport(): DailyReport = repo.generateDailyReport()

    fun refreshReports() = repo.refreshReports()

    fun addCreator(name: String): CreatorAccount? = repo.addCreator(name)

    fun switchCreator(creatorId: String) = repo.switchCreator(creatorId)

    fun deleteCreator(creatorId: String) = repo.deleteCreator(creatorId)

    fun addCustomAgent(name: String, role: String, skills: List<String>): Employee =
        repo.addCustomAgent(name, role, skills)

    fun deleteCustomAgent(employeeId: String) = repo.deleteCustomAgent(employeeId)

    fun updateEmployeeSkills(employeeId: String, skills: List<String>) =
        repo.updateEmployeeSkills(employeeId, skills)

    fun updateDailyLimit(employeeId: String, limit: Int) =
        repo.updateDailyLimit(employeeId, limit)

    class Factory(private val app: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(KantorViewModel::class.java)) {
                return KantorViewModel(app) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
