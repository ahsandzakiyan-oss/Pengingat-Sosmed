package id.asjelita.lessaddiction

import android.app.Application
import id.asjelita.lessaddiction.data.allowlist.AllowlistRepository
import id.asjelita.lessaddiction.data.apps.InstalledAppsRepository
import id.asjelita.lessaddiction.data.backup.BackupRepository
import id.asjelita.lessaddiction.data.discipline.DisciplineRepository
import id.asjelita.lessaddiction.data.tasks.TaskRepository
import id.asjelita.lessaddiction.data.usage.UsageHistoryRecorder
import id.asjelita.lessaddiction.data.websites.WebsiteRepository
import id.asjelita.lessaddiction.data.block.BlockRepository
import id.asjelita.lessaddiction.data.blocking.BlockingStateRepository
import id.asjelita.lessaddiction.data.focus.FocusRepository
import id.asjelita.lessaddiction.data.schedule.ScheduleRepository
import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.settings.SettingsRepository
import id.asjelita.lessaddiction.engine.analytics.UsageReader

/** Dependensi aplikasi dibuat sekali di sini (DI manual, tanpa library tambahan). */
class AppContainer(private val app: Application) {
    val settings = SettingsRepository(app)
    val usageReader = UsageReader(app)
    val database: AppDatabase by lazy { AppDatabase.create(app) }
    val blocks: BlockRepository by lazy { BlockRepository(database) }
    val installedApps = InstalledAppsRepository(app)
    val focus: FocusRepository by lazy { FocusRepository(database) }
    val schedules: ScheduleRepository by lazy { ScheduleRepository(database) }
    val websites: WebsiteRepository by lazy { WebsiteRepository(database) }
    val allowlists: AllowlistRepository by lazy { AllowlistRepository(database) }
    val tasks: TaskRepository by lazy { TaskRepository(app, database) }
    val discipline: DisciplineRepository by lazy { DisciplineRepository(app, database) }
    val backups: BackupRepository by lazy { BackupRepository(app, this) }
    val usageHistory: UsageHistoryRecorder by lazy { UsageHistoryRecorder(database, usageReader) }
    val blockingState: BlockingStateRepository by lazy { BlockingStateRepository(settings, blocks, database) }
}

class LessAddictionApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
