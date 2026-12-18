package id.asjelita.lessaddiction

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.engine.reminder.ReminderService
import id.asjelita.lessaddiction.engine.vpn.DnsVpnService
import id.asjelita.lessaddiction.engine.widget.UsageWidgetProvider
import id.asjelita.lessaddiction.ui.navigation.LessAddictionNavHost
import id.asjelita.lessaddiction.ui.screens.onboarding.OnboardingScreen
import id.asjelita.lessaddiction.ui.theme.La
import id.asjelita.lessaddiction.ui.theme.LessAddictionTheme
import id.asjelita.lessaddiction.ui.theme.isDark
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /** Layar yang diminta dari luar (mis. tombol "Lihat tugas" di pop-up atau widget). */
    private val openRoute = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRoute.value = intent.getStringExtra(EXTRA_OPEN)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ReminderService.createChannels(this)
        id.asjelita.lessaddiction.engine.discipline.PlanReminderReceiver.createChannel(this)
        val repo = (application as LessAddictionApp).container.settings

        openRoute.value = intent?.getStringExtra(EXTRA_OPEN)
        val settingsFlow = repo.settings.map<AppSettings, AppSettings?> { it }

        setContent {
            val loaded by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
            val settings = loaded ?: AppSettings()
            val dark = isDark(settings.themeMode)
            val scope = rememberCoroutineScope()
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            LessAddictionTheme(settings.themeMode) {
                when {
                    loaded == null -> Box(Modifier.fillMaxSize().background(La.colors.background))
                    !settings.onboardingDone -> OnboardingScreen(onFinish = { scope.launch { repo.setOnboardingDone() } })
                    else -> LessAddictionNavHost(openRoute = openRoute.value, onRouteOpened = { openRoute.value = null })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Pastikan layanan pengingat sesuai pengaturan (mis. setelah izin baru diberikan).
        val repo = (application as LessAddictionApp).container.settings
        lifecycleScope.launch {
            val s = repo.current()
            ReminderService.sync(this@MainActivity, s.reminderEnabled)
            if (s.siteBlockingEnabled) DnsVpnService.sync(this@MainActivity, true)
            UsageWidgetProvider.refreshAll(this@MainActivity)
            id.asjelita.lessaddiction.engine.widget.TasksWidgetProvider.refreshAll(this@MainActivity)
            id.asjelita.lessaddiction.engine.widget.RoutineWidgetProvider.refreshAll(this@MainActivity)
            (application as LessAddictionApp).container.tasks.cleanupVoiceNotes()
            id.asjelita.lessaddiction.engine.discipline.PlanReminderReceiver.schedule(this@MainActivity, s.planReminderEnabled, s.planReminderMinute)
        }
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val ROUTE_TASKS = "tasks"
        const val ROUTE_DISCIPLINE = "discipline"
    }
}
