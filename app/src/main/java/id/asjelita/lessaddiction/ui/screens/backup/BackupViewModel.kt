package id.asjelita.lessaddiction.ui.screens.backup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.data.backup.BackupData
import id.asjelita.lessaddiction.data.backup.LocalBackup
import id.asjelita.lessaddiction.ui.common.container
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BackupMessage { SAVED, EXPORTED, FAILED, INVALID, RESTORED }

data class BackupUiState(
    val local: List<LocalBackup> = emptyList(),
    val pending: BackupData? = null,
    val message: BackupMessage? = null,
    val busy: Boolean = false,
    val locked: Boolean = false,
)

class BackupViewModel(private val c: AppContainer) : ViewModel() {

    private val local = MutableStateFlow(c.backups.localBackups())
    private val pending = MutableStateFlow<BackupData?>(null)
    private val message = MutableStateFlow<BackupMessage?>(null)
    private val busy = MutableStateFlow(false)
    private val locked = c.blockingState.state(5_000).map { it.strictLocked }

    val state: StateFlow<BackupUiState> = combine(local, pending, message, busy, locked) { l, p, m, b, lk ->
        BackupUiState(l, p, m, b, lk)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUiState(local = local.value))

    private fun task(block: suspend () -> Unit) = viewModelScope.launch {
        busy.value = true
        message.value = null
        try {
            block()
        } catch (e: Exception) {
            message.value = BackupMessage.FAILED
        } finally {
            busy.value = false
            local.value = c.backups.localBackups()
        }
    }

    fun createLocal() = task { message.value = if (c.backups.createLocal()) BackupMessage.SAVED else BackupMessage.FAILED }

    fun export(uri: Uri) = task { message.value = if (c.backups.exportTo(uri)) BackupMessage.EXPORTED else BackupMessage.FAILED }

    fun openFile(uri: Uri) = task {
        val d = c.backups.readFrom(uri)
        if (d == null) message.value = BackupMessage.INVALID else pending.value = d
    }

    fun openLocal(b: LocalBackup) = task {
        val d = c.backups.readLocal(b)
        if (d == null) message.value = BackupMessage.INVALID else pending.value = d
    }

    fun cancelRestore() {
        pending.value = null
    }

    fun confirmRestore() = task {
        val d = pending.value ?: return@task
        pending.value = null
        if (state.value.locked) return@task
        // Cadangan otomatis dulu, supaya pemulihan bisa dibatalkan dengan memulihkan cadangan ini.
        c.backups.createLocal()
        c.backups.restore(d)
        message.value = BackupMessage.RESTORED
    }

    companion object {
        val Factory = viewModelFactory { initializer { BackupViewModel(container()) } }
    }
}
