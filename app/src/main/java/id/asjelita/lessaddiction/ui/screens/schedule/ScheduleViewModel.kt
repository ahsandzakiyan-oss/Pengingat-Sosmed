package id.asjelita.lessaddiction.ui.screens.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.data.db.PauseEventEntity
import id.asjelita.lessaddiction.domain.blocking.BlockState
import id.asjelita.lessaddiction.domain.blocking.ScheduleSpec
import id.asjelita.lessaddiction.ui.common.container
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScheduleUiState(
    val loading: Boolean = true,
    val schedules: List<ScheduleSpec> = emptyList(),
    val block: BlockState = BlockState(),
    val pauses: List<PauseEventEntity> = emptyList(),
)

class ScheduleViewModel(private val c: AppContainer) : ViewModel() {

    val state: StateFlow<ScheduleUiState> =
        combine(c.blockingState.schedules, c.blockingState.state(5_000), c.schedules.pauses) { list, block, pauses ->
            ScheduleUiState(loading = false, schedules = list, block = block, pauses = pauses)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScheduleUiState())

    fun setEnabled(id: Long, on: Boolean) = viewModelScope.launch {
        if (!state.value.block.strictLocked) c.schedules.setEnabled(id, on)
    }

    fun pause(s: ScheduleSpec, minutes: Int) = viewModelScope.launch {
        if (!state.value.block.strictLocked) c.schedules.pause(s.id, s.name, minutes)
    }

    fun resume(id: Long) = viewModelScope.launch { c.schedules.resume(id) }

    fun endSession(id: Long) = viewModelScope.launch { c.focus.endEarly(id) }

    companion object {
        val Factory = viewModelFactory { initializer { ScheduleViewModel(container()) } }
    }
}
