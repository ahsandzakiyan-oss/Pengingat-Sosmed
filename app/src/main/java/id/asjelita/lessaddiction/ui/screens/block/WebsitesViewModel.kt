package id.asjelita.lessaddiction.ui.screens.block

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.data.db.BlockedWebsiteEntity
import id.asjelita.lessaddiction.engine.vpn.DnsVpnService
import id.asjelita.lessaddiction.ui.common.app
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WebsitesUiState(
    val loading: Boolean = true,
    val sites: List<BlockedWebsiteEntity> = emptyList(),
    val enabled: Boolean = false,
    val running: Boolean = false,
    val locked: Boolean = false,
    val failed: Boolean = false,
)

class WebsitesViewModel(private val app: android.app.Application, private val c: AppContainer) : ViewModel() {

    private val running = MutableStateFlow(DnsVpnService.running)
    private val failed = MutableStateFlow(false)

    val state: StateFlow<WebsitesUiState> = combine(
        c.websites.all,
        c.settings.settings,
        running,
        c.blockingState.state(5_000),
        failed,
    ) { sites, s, r, b, f ->
        WebsitesUiState(loading = false, sites = sites, enabled = s.siteBlockingEnabled, running = r, locked = b.strictLocked, failed = f)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WebsitesUiState())

    fun refresh() {
        running.value = DnsVpnService.running
    }

    /** Dipanggil setelah pengguna memberi izin VPN (atau izin sudah ada). */
    fun turnOn() = viewModelScope.launch {
        c.settings.setSiteBlocking(true)
        failed.value = false
        DnsVpnService.start(app)
        delay(1_200)
        running.value = DnsVpnService.running
        if (!DnsVpnService.running) failed.value = true
    }

    fun turnOff() = viewModelScope.launch {
        if (state.value.locked) return@launch
        c.settings.setSiteBlocking(false)
        DnsVpnService.stop(app)
        delay(600)
        running.value = DnsVpnService.running
        failed.value = false
    }

    suspend fun add(domain: String, category: String): Boolean = c.websites.add(domain, category)
    suspend fun edit(site: BlockedWebsiteEntity, domain: String, category: String): Boolean = c.websites.edit(site, domain, category)
    fun addPreset(key: String, label: String) = viewModelScope.launch {
        c.websites.addAll(id.asjelita.lessaddiction.data.websites.WebsiteRepository.PRESETS[key].orEmpty(), label)
    }
    fun setEnabled(id: Long, on: Boolean) = viewModelScope.launch {
        if (on || !state.value.locked) c.websites.setEnabled(id, on)
    }
    fun delete(id: Long) = viewModelScope.launch {
        if (!state.value.locked) c.websites.delete(id)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val a = app()
                WebsitesViewModel(a, a.container)
            }
        }
    }
}
