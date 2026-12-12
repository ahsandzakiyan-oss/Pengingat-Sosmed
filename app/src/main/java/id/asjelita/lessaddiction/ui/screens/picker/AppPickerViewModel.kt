package id.asjelita.lessaddiction.ui.screens.picker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.data.apps.InstalledApp
import id.asjelita.lessaddiction.data.apps.InstalledAppsRepository
import id.asjelita.lessaddiction.data.block.BlockRepository
import id.asjelita.lessaddiction.ui.common.container
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PickerUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val query: String = "",
    val apps: List<InstalledApp> = emptyList(),
    val alreadyBlocked: Set<String> = emptySet(),
    val selected: Set<String> = emptySet(),
)

class AppPickerViewModel(
    private val installed: InstalledAppsRepository,
    private val blocks: BlockRepository,
) : ViewModel() {

    private val all = MutableStateFlow<List<InstalledApp>?>(null)
    private val error = MutableStateFlow(false)
    private val query = MutableStateFlow("")
    private val selected = MutableStateFlow<Set<String>>(emptySet())

    val state: StateFlow<PickerUiState> = combine(all, query, selected, blocks.blockedApps, error) { list, q, sel, blocked, err ->
        val filtered = list.orEmpty().filter { q.isBlank() || it.label.contains(q.trim(), ignoreCase = true) }
        PickerUiState(
            loading = list == null && !err,
            error = err,
            query = q,
            apps = filtered,
            alreadyBlocked = blocked.map { it.packageName }.toSet(),
            selected = sel,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PickerUiState())

    init {
        viewModelScope.launch {
            runCatching { installed.launchableApps() }
                .onSuccess { all.value = it }
                .onFailure { error.value = true }
        }
    }

    fun setQuery(q: String) {
        query.value = q
    }

    fun toggle(pkg: String) {
        selected.value = if (pkg in selected.value) selected.value - pkg else selected.value + pkg
    }

    fun save(onDone: () -> Unit) = viewModelScope.launch {
        val list = all.value.orEmpty().filter { it.packageName in selected.value }
        blocks.add(list.map { it.packageName to it.label })
        onDone()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val c = container()
                AppPickerViewModel(c.installedApps, c.blocks)
            }
        }
    }
}
