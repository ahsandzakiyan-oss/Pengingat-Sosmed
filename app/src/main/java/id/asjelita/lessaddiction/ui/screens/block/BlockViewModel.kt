package id.asjelita.lessaddiction.ui.screens.block

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.data.block.BlockRepository
import id.asjelita.lessaddiction.data.blocking.BlockingStateRepository
import id.asjelita.lessaddiction.data.db.BlockedAppEntity
import id.asjelita.lessaddiction.data.settings.SettingsRepository
import id.asjelita.lessaddiction.engine.blocking.BlockAccessibilityService
import id.asjelita.lessaddiction.ui.common.app
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BlockUiState(
    val loading: Boolean = true,
    val apps: List<BlockedAppEntity> = emptyList(),
    val blockingActive: Boolean = false,
    val accessibilityOn: Boolean = false,
    /** Mode Ketat: pengaturan blokir terkunci sampai [lockedUntil]. */
    val locked: Boolean = false,
    val lockedUntil: Long = 0,
)

class BlockViewModel(
    private val app: Application,
    private val settings: SettingsRepository,
    private val blocks: BlockRepository,
    blockingState: BlockingStateRepository,
) : ViewModel() {

    private val a11y = MutableStateFlow(BlockAccessibilityService.isEnabled(app))

    val state: StateFlow<BlockUiState> =
        combine(blocks.blockedApps, settings.settings, a11y, blockingState.state(5_000)) { apps, s, on, b ->
            BlockUiState(
                loading = false,
                apps = apps,
                blockingActive = s.blockingActive,
                accessibilityOn = on,
                locked = b.strictLocked,
                lockedUntil = b.activeSession?.plannedEndAt ?: 0,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BlockUiState())

    fun refresh() {
        a11y.value = BlockAccessibilityService.isEnabled(app)
    }

    // Saat Mode Ketat aktif, blokir hanya bisa ditambah, tidak bisa dikurangi.
    fun setBlocking(on: Boolean) = viewModelScope.launch {
        if (on || !state.value.locked) settings.setBlockingActive(on)
    }
    fun setEnabled(pkg: String, on: Boolean) = viewModelScope.launch {
        if (on || !state.value.locked) blocks.setEnabled(pkg, on)
    }
    fun remove(pkg: String) = viewModelScope.launch {
        if (!state.value.locked) blocks.remove(pkg)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val a = app()
                BlockViewModel(a, a.container.settings, a.container.blocks, a.container.blockingState)
            }
        }
    }
}
