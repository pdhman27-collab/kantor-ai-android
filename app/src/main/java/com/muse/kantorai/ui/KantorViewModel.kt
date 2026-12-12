package com.muse.kantorai.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.muse.kantorai.data.CreatorAccount
import com.muse.kantorai.data.DailyReport
import com.muse.kantorai.data.Employee
import com.muse.kantorai.data.Invite
import com.muse.kantorai.data.KantorRepository
import com.muse.kantorai.data.MuseAccount
import com.muse.kantorai.data.OfficeState
import com.muse.kantorai.data.SecurityCheckResult
import com.muse.kantorai.data.TaskItem
import kotlinx.coroutines.flow.StateFlow

class KantorViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = KantorRepository(application)

    val state: StateFlow<OfficeState> = repo.state
    val gateChecks: StateFlow<List<SecurityCheckResult>> = repo.gateChecks
    val reports: StateFlow<List<DailyReport>> = repo.reports
    val creators: StateFlow<List<CreatorAccount>> = repo.creators
    val activeCreatorId: StateFlow<String> = repo.activeCreatorId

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

    fun setObrolanSukarela(enabled: Boolean) = repo.setObrolanSukarela(enabled)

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
