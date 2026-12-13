package id.asjelita.lessaddiction.ui.screens.home

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.data.db.TaskEntity
import id.asjelita.lessaddiction.data.focus.FocusRepository
import id.asjelita.lessaddiction.domain.blocking.BlockState
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.engine.analytics.UsageReader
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
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    val hasUsageAccess: Boolean = true,
    val accessibilityOn: Boolean = false,
    val screenTimeMs: Long = 0,
    val socialMs: Long = 0,
    val dailyLimitMin: Int = 60,
    val reminderEnabled: Boolean = false,
    val intervalMin: Int = 15,
    val blocklistCount: Int = 0,
    val block: BlockState = BlockState(),
    val focusTodayMs: Long = 0,
    val openTasks: List<TaskEntity> = emptyList(),
)

private data class UsagePart(
    val loaded: Boolean = false,
    val access: Boolean = true,
    val a11y: Boolean = false,
    val screenMs: Long = 0,
    val socialMs: Long = 0,
)

class HomeViewModel(private val app: Application, private val c: AppContainer) : ViewModel() {

    private val ticks = MutableStateFlow(0)
    private val dayStart = UsageReader.startOfToday()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val usage = combine(c.settings.settings, ticks) { s, _ -> s }
        .flatMapLatest { s ->
            flow {
                while (true) {
                    emit(readUsage(s))
                    delay(30_000)
                }
            }
        }
        .flowOn(Dispatchers.Default)

    val state: StateFlow<HomeUiState> = combine(
        usage,
        c.settings.settings,
        c.blocks.enabledPackages,
        c.blockingState.state(5_000),
        combine(c.focus.focusMsSince(dayStart), c.tasks.all) { f, t -> f to t.filter { !it.done } },
    ) { u, s, bl, block, (sessions, tasks) ->
        HomeUiState(
            loading = !u.loaded,
            hasUsageAccess = u.access,
            accessibilityOn = u.a11y,
            screenTimeMs = u.screenMs,
            socialMs = u.socialMs,
            dailyLimitMin = s.dailyLimitMin,
            reminderEnabled = s.reminderEnabled,
            intervalMin = s.reminderIntervalMin,
            blocklistCount = bl.size,
            block = block,
            focusTodayMs = FocusRepository.totalMs(sessions, dayStart, block.now),
            openTasks = tasks,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun refresh() {
        ticks.value = ticks.value + 1
    }

    fun endSession(id: Long) = viewModelScope.launch { c.focus.endEarly(id) }

    private fun readUsage(s: AppSettings): UsagePart {
        val access = c.usageReader.hasAccess()
        val snap = if (access) c.usageReader.readToday(s.socialApps) else null
        return UsagePart(
            loaded = true,
            access = access,
            a11y = BlockAccessibilityService.isEnabled(app),
            screenMs = snap?.screenTimeMs ?: 0,
            socialMs = snap?.socialMs ?: 0,
        )
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val a = app()
                HomeViewModel(a, a.container)
            }
        }
    }
}
