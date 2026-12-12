package id.asjelita.lessaddiction.ui.screens.settings

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.data.settings.SettingsRepository
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.domain.model.KnownApp
import id.asjelita.lessaddiction.domain.model.KnownApps
import id.asjelita.lessaddiction.domain.model.ThemeMode
import id.asjelita.lessaddiction.engine.Permissions
import id.asjelita.lessaddiction.engine.analytics.UsageReader
import id.asjelita.lessaddiction.engine.blocking.BlockAccessibilityService
import id.asjelita.lessaddiction.engine.reminder.ReminderService
import id.asjelita.lessaddiction.ui.common.app
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PermissionStatus(
    val usageAccess: Boolean = false,
    val notifications: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val accessibility: Boolean = false,
    val overlay: Boolean = false,
    val vpnRunning: Boolean = false,
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val permissions: PermissionStatus = PermissionStatus(),
    val socialApps: List<KnownApp> = emptyList(),
)

class SettingsViewModel(
    private val app: Application,
    private val repo: SettingsRepository,
    reader: UsageReader,
) : ViewModel() {

    private val perms = MutableStateFlow(readPermissions())
    private val installedSocial = KnownApps.all.filter { reader.isInstalled(it.packageName) }

    val state: StateFlow<SettingsUiState> = combine(repo.settings, perms) { s, p ->
        SettingsUiState(s, p, installedSocial)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(socialApps = installedSocial))

    fun refreshPermissions() {
        perms.value = readPermissions()
    }

    private fun readPermissions() = PermissionStatus(
        usageAccess = Permissions.hasUsageAccess(app),
        notifications = Permissions.hasNotifications(app),
        batteryUnrestricted = Permissions.isBatteryUnrestricted(app),
        accessibility = BlockAccessibilityService.isEnabled(app),
        overlay = android.provider.Settings.canDrawOverlays(app),
        vpnRunning = id.asjelita.lessaddiction.engine.vpn.DnsVpnService.running,
    )

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { repo.setTheme(mode) }

    fun setReminderEnabled(on: Boolean) = viewModelScope.launch {
        repo.setReminderEnabled(on)
        ReminderService.sync(app, on)
    }

    fun setInterval(min: Int) = viewModelScope.launch { repo.setInterval(min) }
    fun setReminderOverlay(on: Boolean) = viewModelScope.launch { repo.setReminderOverlay(on) }
    fun setWidgetDarkText(on: Boolean) = viewModelScope.launch {
        repo.setWidgetDarkText(on)
        id.asjelita.lessaddiction.engine.widget.UsageWidgetProvider.refreshAll(app)
    }
    fun setDailyLimit(min: Int) = viewModelScope.launch { repo.setDailyLimit(min) }
    fun setSocialApp(pkg: String, counted: Boolean) = viewModelScope.launch { repo.setSocialApp(pkg, counted) }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val a = app()
                SettingsViewModel(a, a.container.settings, a.container.usageReader)
            }
        }
    }
}
