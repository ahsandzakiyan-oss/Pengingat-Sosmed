package id.asjelita.lessaddiction.ui.screens.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.data.apps.InstalledApp
import id.asjelita.lessaddiction.data.db.AllowlistWithApps
import id.asjelita.lessaddiction.data.db.BlockedWebsiteEntity
import id.asjelita.lessaddiction.data.db.TargetKind
import id.asjelita.lessaddiction.ui.common.container
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScheduleForm(
    val name: String = "",
    val startMinute: Int = 8 * 60,
    val endMinute: Int = 16 * 60,
    val days: Set<Int> = (1..5).toSet(),
    val apps: Set<String> = emptySet(),
    val enabled: Boolean = true,
    val query: String = "",
    val sites: Set<String> = emptySet(),
    val allowOnly: Boolean = false,
    val allowlistId: Long? = null,
) {
    val valid: Boolean
        get() = name.isNotBlank() && days.isNotEmpty() &&
            (if (allowOnly) allowlistId != null else apps.isNotEmpty() || sites.isNotEmpty())
}

data class EditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val form: ScheduleForm = ScheduleForm(),
    val apps: List<InstalledApp> = emptyList(),
    val locked: Boolean = false,
    val websites: List<BlockedWebsiteEntity> = emptyList(),
    val allowlists: List<AllowlistWithApps> = emptyList(),
    val siteFilterOn: Boolean = false,
)

class ScheduleEditorViewModel(private val c: AppContainer, private val id: Long) : ViewModel() {

    private val form = MutableStateFlow<ScheduleForm?>(null)
    private val apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val locked = c.blockingState.state(5_000).map { it.strictLocked }

    private val extras = combine(c.websites.all, c.allowlists.all, c.settings.settings) { w, a, s -> Triple(w, a, s.siteBlockingEnabled) }

    val state: StateFlow<EditorUiState> = combine(form, apps, locked, extras) { f, list, l, ex ->
        val q = f?.query?.trim().orEmpty()
        EditorUiState(
            websites = ex.first,
            allowlists = ex.second,
            siteFilterOn = ex.third,
            loading = f == null,
            isNew = id == 0L,
            form = f ?: ScheduleForm(),
            apps = list.filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) }
                .sortedByDescending { f != null && it.packageName in f.apps },
            locked = l,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorUiState())

    init {
        viewModelScope.launch {
            val list = runCatching { c.installedApps.launchableApps() }.getOrDefault(emptyList())
            apps.value = list
            form.value = if (id == 0L) {
                val blocklist = runCatching { c.blocks.enabledPackages.first() }.getOrDefault(emptySet())
                ScheduleForm(apps = blocklist.filter { b -> list.any { it.packageName == b } }.toSet())
            } else {
                val d = c.schedules.get(id)
                if (d == null) {
                    ScheduleForm()
                } else {
                    ScheduleForm(
                        name = d.schedule.name,
                        startMinute = d.schedule.startMinute,
                        endMinute = d.schedule.endMinute,
                        days = d.days.map { it.dayOfWeek }.toSet(),
                        apps = d.targets.filter { it.kind == TargetKind.APP }.map { it.value }.toSet(),
                        enabled = d.schedule.enabled,
                        sites = d.targets.filter { it.kind == TargetKind.WEBSITE }.map { it.value }.toSet(),
                        allowOnly = d.schedule.allowlistId != null,
                        allowlistId = d.schedule.allowlistId,
                    )
                }
            }
        }
    }

    private fun edit(block: (ScheduleForm) -> ScheduleForm) {
        form.value = form.value?.let(block)
    }

    fun setName(v: String) = edit { it.copy(name = v.take(40)) }
    fun setStart(m: Int) = edit { it.copy(startMinute = m) }
    fun setEnd(m: Int) = edit { it.copy(endMinute = m) }
    fun setDays(d: Set<Int>) = edit { it.copy(days = d) }
    fun toggleDay(d: Int) = edit { f -> f.copy(days = if (d in f.days) f.days - d else f.days + d) }
    fun toggleApp(p: String) = edit { f -> f.copy(apps = if (p in f.apps) f.apps - p else f.apps + p) }
    fun setQuery(q: String) = edit { it.copy(query = q) }
    fun setAllowOnly(on: Boolean) = edit { it.copy(allowOnly = on) }
    fun setAllowlist(id: Long) = edit { it.copy(allowlistId = id) }
    fun toggleSite(d: String) = edit { f -> f.copy(sites = if (d in f.sites) f.sites - d else f.sites + d) }

    fun save(onDone: () -> Unit) = viewModelScope.launch {
        val f = form.value ?: return@launch
        if (!f.valid || state.value.locked) return@launch
        c.schedules.save(id, f.name, f.startMinute, f.endMinute, f.enabled, f.days, f.apps, f.sites, if (f.allowOnly) f.allowlistId else null)
        onDone()
    }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        if (id == 0L || state.value.locked) return@launch
        c.schedules.delete(id)
        onDone()
    }

    companion object {
        fun factory(id: Long) = viewModelFactory { initializer { ScheduleEditorViewModel(container(), id) } }
    }
}
