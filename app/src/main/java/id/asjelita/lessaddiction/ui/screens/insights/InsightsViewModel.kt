package id.asjelita.lessaddiction.ui.screens.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.data.settings.SettingsRepository
import id.asjelita.lessaddiction.domain.model.UsageSnapshot
import id.asjelita.lessaddiction.engine.analytics.UsageReader
import id.asjelita.lessaddiction.ui.common.container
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

data class InsightsUiState(
    val loading: Boolean = true,
    val hasUsageAccess: Boolean = true,
    val snapshot: UsageSnapshot = UsageSnapshot(),
)

class InsightsViewModel(
    settings: SettingsRepository,
    private val reader: UsageReader,
) : ViewModel() {

    private val ticks = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<InsightsUiState> = combine(settings.settings, ticks) { s, _ -> s }
        .flatMapLatest { s ->
            flow {
                while (true) {
                    val access = reader.hasAccess()
                    emit(
                        InsightsUiState(
                            loading = false,
                            hasUsageAccess = access,
                            snapshot = if (access) reader.readToday(s.socialApps) else UsageSnapshot(),
                        ),
                    )
                    delay(60_000)
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    fun refresh() {
        ticks.value = ticks.value + 1
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val c = container()
                InsightsViewModel(c.settings, c.usageReader)
            }
        }
    }
}
