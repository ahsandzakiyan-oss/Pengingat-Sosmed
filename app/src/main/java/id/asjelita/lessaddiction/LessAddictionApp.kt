package id.asjelita.lessaddiction

import android.app.Application
import id.asjelita.lessaddiction.data.settings.SettingsRepository
import id.asjelita.lessaddiction.engine.analytics.UsageReader

/** Dependensi aplikasi dibuat sekali di sini (DI manual, tanpa library tambahan). */
class AppContainer(app: Application) {
    val settings = SettingsRepository(app)
    val usageReader = UsageReader(app)
}

class LessAddictionApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
