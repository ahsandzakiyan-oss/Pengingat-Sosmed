package id.asjelita.lessaddiction.ui.screens.quick

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.data.apps.InstalledApp
import id.asjelita.lessaddiction.data.db.AllowlistWithApps
import id.asjelita.lessaddiction.data.db.BlockedWebsiteEntity
import id.asjelita.lessaddiction.data.db.SessionKind
import id.asjelita.lessaddiction.ui.common.container
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QuickForm(
    val minutes: Int,
    val strict: Boolean,
    val query: String = "",
    val selected: Set<String> = emptySet(),
    val sites: Set<String> = emptySet(),
    val allowOnly: Boolean = false,
    val allowlistId: Long? = null,
) {
    val valid: Boolean get() = if (allowOnly) allowlistId != null else selected.isNotEmpty() || sites.isNotEmpty()
}

data class QuickUiState(
    val loading: Boolean = true,
    val apps: List<InstalledApp> = emptyList(),
    val form: QuickForm = QuickForm(30, false),
    val sessionRunning: Boolean = false,
    val websites: List<BlockedWebsiteEntity> = emptyList(),
    val allowlists: List<AllowlistWithApps> = emptyList(),
    val siteFilterOn: Boolean = false,
)

class QuickBlockViewModel(private val c: AppContainer, val kind: String) : ViewModel() {

    private val apps = MutableStateFlow<List<InstalledApp>?>(null)
    private val form = MutableStateFlow(
        QuickForm(minutes = if (kind == SessionKind.FOCUS) 25 else 30, strict = kind == SessionKind.FOCUS),
    )
    private val running = c.blockingState.state(5_000).map { it.activeSession != null }

    private val extras = combine(c.websites.all, c.allowlists.all, c.settings.settings) { w, a, s -> Triple(w, a, s.siteBlockingEnabled) }

    val state: StateFlow<QuickUiState> = combine(apps, form, running, extras) { list, f, r, ex ->
        val q = f.query.trim()
        QuickUiState(
            websites = ex.first,
            allowlists = ex.second,
            siteFilterOn = ex.third,
            loading = list == null,
            apps = list.orEmpty()
                .filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) }
                .sortedByDescending { it.packageName in f.selected },
            form = f,
            sessionRunning = r,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuickUiState())

    init {
        viewModelScope.launch {
            val blocklist = runCatching { c.blocks.enabledPackages.first() }.getOrDefault(emptySet())
            val list = runCatching { c.installedApps.launchableApps() }.getOrDefault(emptyList())
            form.value = form.value.copy(selected = blocklist.filter { b -> list.any { it.packageName == b } }.toSet())
            apps.value = list
        }
    }

    fun setMinutes(m: Int) { form.value = form.value.copy(minutes = m.coerceIn(5, 600)) }
    fun setStrict(on: Boolean) { form.value = form.value.copy(strict = on) }
    fun setQuery(q: String) { form.value = form.value.copy(query = q) }
    fun toggle(pkg: String) {
        val sel = form.value.selected
        form.value = form.value.copy(selected = if (pkg in sel) sel - pkg else sel + pkg)
    }

    fun setAllowOnly(on: Boolean) { form.value = form.value.copy(allowOnly = on) }
    fun setAllowlist(id: Long) { form.value = form.value.copy(allowlistId = id) }
    fun toggleSite(domain: String) {
        val s = form.value.sites
        form.value = form.value.copy(sites = if (domain in s) s - domain else s + domain)
    }

    fun start(onStarted: () -> Unit) = viewModelScope.launch {
        val f = form.value
        if (!f.valid) return@launch
        c.focus.start(kind, f.minutes, f.strict, f.selected, f.sites, if (f.allowOnly) f.allowlistId else null)
        onStarted()
    }

    companion object {
        fun factory(kind: String) = viewModelFactory {
            initializer { QuickBlockViewModel(container(), kind) }
        }
    }
}
