package com.muse.kantorai.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.muse.kantorai.data.Invite
import com.muse.kantorai.data.KantorRepository
import com.muse.kantorai.data.OfficeState
import com.muse.kantorai.data.SecurityCheckResult
import kotlinx.coroutines.flow.StateFlow

class KantorViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = KantorRepository(application)

    val state: StateFlow<OfficeState> = repo.state
    val gateChecks: StateFlow<List<SecurityCheckResult>> = repo.gateChecks

    fun runGateChecks() = repo.runGateChecks()

    fun gateChecksPassed(): Boolean = repo.allGateChecksPassed()

    fun activate() = repo.activate()

    fun sendMessage(text: String) = repo.sendOwnerMessage(text)

    fun generateInvite(): Invite = repo.generateInvite()

    fun joinWithCode(code: String): Boolean = repo.joinWithCode(code)

    fun revokeExternal(employeeId: String) = repo.revokeExternal(employeeId)

    fun requestSensitiveAction(action: String, detail: String) =
        repo.requestSensitiveAction(action, detail)

    fun decideApproval(id: String, approve: Boolean) = repo.decideApproval(id, approve)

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
