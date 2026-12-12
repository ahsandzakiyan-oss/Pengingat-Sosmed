package id.asjelita.lessaddiction.ui.screens.allowlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.data.apps.InstalledApp
import id.asjelita.lessaddiction.data.db.AllowlistWithApps
import id.asjelita.lessaddiction.ui.common.container
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AllowlistsViewModel(c: AppContainer) : ViewModel() {
    val lists: StateFlow<List<AllowlistWithApps>?> = c.allowlists.all
        .map<List<AllowlistWithApps>, List<AllowlistWithApps>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory = viewModelFactory { initializer { AllowlistsViewModel(container()) } }
    }
}

data class AllowlistForm(val name: String = "", val apps: Set<String> = emptySet(), val query: String = "") {
    val valid: Boolean get() = name.isNotBlank() && apps.isNotEmpty()
}

data class AllowlistEditorState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val form: AllowlistForm = AllowlistForm(),
    val apps: List<InstalledApp> = emptyList(),
    val locked: Boolean = false,
)

class AllowlistEditorViewModel(private val c: AppContainer, private val id: Long) : ViewModel() {

    private val form = MutableStateFlow<AllowlistForm?>(null)
    private val apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val locked = c.blockingState.state(5_000).map { it.strictLocked }

    val state: StateFlow<AllowlistEditorState> = combine(form, apps, locked) { f, list, l ->
        val q = f?.query?.trim().orEmpty()
        AllowlistEditorState(
            loading = f == null,
            isNew = id == 0L,
            form = f ?: AllowlistForm(),
            apps = list.filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) }
                .sortedByDescending { f != null && it.packageName in f.apps },
            locked = l,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AllowlistEditorState())

    init {
        viewModelScope.launch {
            apps.value = runCatching { c.installedApps.launchableApps() }.getOrDefault(emptyList())
            val existing = if (id != 0L) c.allowlists.get(id) else null
            form.value = AllowlistForm(
                name = existing?.list?.name.orEmpty(),
                apps = existing?.apps?.map { it.packageName }?.toSet().orEmpty(),
            )
        }
    }

    fun setName(v: String) { form.value = form.value?.copy(name = v.take(40)) }
    fun setQuery(v: String) { form.value = form.value?.copy(query = v) }
    fun toggle(pkg: String) {
        val f = form.value ?: return
        form.value = f.copy(apps = if (pkg in f.apps) f.apps - pkg else f.apps + pkg)
    }

    fun save(onDone: () -> Unit) = viewModelScope.launch {
        val f = form.value ?: return@launch
        if (!f.valid || state.value.locked) return@launch
        c.allowlists.save(id, f.name, f.apps)
        onDone()
    }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        if (id == 0L || state.value.locked) return@launch
        c.allowlists.delete(id)
        onDone()
    }

    companion object {
        fun factory(id: Long) = viewModelFactory { initializer { AllowlistEditorViewModel(container(), id) } }
    }
}
