package id.asjelita.lessaddiction

import android.app.Application
import id.asjelita.lessaddiction.data.apps.InstalledAppsRepository
import id.asjelita.lessaddiction.data.block.BlockRepository
import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.settings.SettingsRepository
import id.asjelita.lessaddiction.engine.analytics.UsageReader

/** Dependensi aplikasi dibuat sekali di sini (DI manual, tanpa library tambahan). */
class AppContainer(app: Application) {
    val settings = SettingsRepository(app)
    val usageReader = UsageReader(app)
    val database: AppDatabase by lazy { AppDatabase.create(app) }
    val blocks: BlockRepository by lazy { BlockRepository(database) }
    val installedApps = InstalledAppsRepository(app)
}

class LessAddictionApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
