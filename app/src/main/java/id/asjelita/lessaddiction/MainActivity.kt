package id.asjelita.lessaddiction

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.engine.reminder.ReminderService
import id.asjelita.lessaddiction.ui.navigation.LessAddictionNavHost
import id.asjelita.lessaddiction.ui.theme.LessAddictionTheme
import id.asjelita.lessaddiction.ui.theme.isDark
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ReminderService.createChannels(this)
        val repo = (application as LessAddictionApp).container.settings

        setContent {
            val settings by repo.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val dark = isDark(settings.themeMode)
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
                LessAddictionNavHost()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Pastikan layanan pengingat sesuai pengaturan (mis. setelah izin baru diberikan).
        val repo = (application as LessAddictionApp).container.settings
        lifecycleScope.launch {
            ReminderService.sync(this@MainActivity, repo.current().reminderEnabled)
        }
    }
}
