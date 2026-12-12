package id.asjelita.lessaddiction.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.data.settings.SettingsRepository
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.engine.analytics.UsageReader
import android.app.Application
import id.asjelita.lessaddiction.data.block.BlockRepository
import id.asjelita.lessaddiction.engine.blocking.BlockAccessibilityService
import id.asjelita.lessaddiction.ui.common.app
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val loading: Boolean = true,
    val hasUsageAccess: Boolean = true,
    val screenTimeMs: Long = 0,
    val socialMs: Long = 0,
    val dailyLimitMin: Int = 60,
    val reminderEnabled: Boolean = false,
    val intervalMin: Int = 15,
    val blockedCount: Int = 0,
    val blockingActive: Boolean = false,
    val accessibilityOn: Boolean = false,
)

class HomeViewModel(
    private val app: Application,
    private val settings: SettingsRepository,
    private val reader: UsageReader,
    blocks: BlockRepository,
) : ViewModel() {

    private val ticks = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<HomeUiState> = combine(settings.settings, blocks.enabledPackages, ticks) { s, pkgs, _ -> s to pkgs.size }
        .flatMapLatest { (s, count) ->
            flow {
                while (true) {
                    emit(build(s, count))
                    delay(30_000)
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun refresh() {
        ticks.value = ticks.value + 1
    }

    private fun build(s: AppSettings, blockedCount: Int): HomeUiState {
        val access = reader.hasAccess()
        val snap = if (access) reader.readToday(s.socialApps) else null
        return HomeUiState(
            loading = false,
            hasUsageAccess = access,
            screenTimeMs = snap?.screenTimeMs ?: 0,
            socialMs = snap?.socialMs ?: 0,
            dailyLimitMin = s.dailyLimitMin,
            reminderEnabled = s.reminderEnabled,
            intervalMin = s.reminderIntervalMin,
            blockedCount = blockedCount,
            blockingActive = s.blockingActive,
            accessibilityOn = BlockAccessibilityService.isEnabled(app),
        )
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val a = app()
                HomeViewModel(a, a.container.settings, a.container.usageReader, a.container.blocks)
            }
        }
    }
}
