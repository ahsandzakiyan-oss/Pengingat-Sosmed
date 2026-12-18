package id.asjelita.lessaddiction.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BlockedAppEntity::class,
        BlockedWebsiteEntity::class,
        ScheduleEntity::class,
        ScheduleDayEntity::class,
        ScheduleTargetEntity::class,
        AllowlistEntity::class,
        AllowlistAppEntity::class,
        FocusSessionEntity::class,
        UsageHistoryEntity::class,
        BlockEventEntity::class,
        SessionTargetEntity::class,
        PauseEventEntity::class,
        TaskEntity::class,
        HabitEntity::class,
        HabitCheckEntity::class,
        PlanItemEntity::class,
        ReflectionEntity::class,
        UrgeLogEntity::class,
        SelfMessageEntity::class,
        IntentionEventEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun blockedApps(): BlockedAppDao
    abstract fun blockEvents(): BlockEventDao
    abstract fun schedules(): ScheduleDao
    abstract fun focus(): FocusDao
    abstract fun websites(): WebsiteDao
    abstract fun allowlists(): AllowlistDao
    abstract fun usageHistory(): UsageHistoryDao
    abstract fun tasks(): TaskDao
    abstract fun discipline(): DisciplineDao

    companion object {
        /** Versi 1 → 2: target sesi, jeda jadwal, dan riwayat jeda. Data lama tetap aman. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `session_targets` (`sessionId` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                        "`value` TEXT NOT NULL, PRIMARY KEY(`sessionId`, `kind`, `value`), FOREIGN KEY(`sessionId`) " +
                        "REFERENCES `focus_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_targets_sessionId` ON `session_targets` (`sessionId`)")
                db.execSQL("ALTER TABLE `schedules` ADD COLUMN `pausedUntil` INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pause_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`scheduleId` INTEGER NOT NULL, `scheduleName` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, " +
                        "`plannedEndAt` INTEGER NOT NULL, `endedAt` INTEGER)",
                )
            }
        }

        /** Versi 2 → 3: mode "semua kecuali daftar diizinkan" untuk sesi. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `focus_sessions` ADD COLUMN `allowlistId` INTEGER")
            }
        }

        /** Versi 3 → 4: pengingat tugas. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, " +
                        "`done` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `doneAt` INTEGER)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_done` ON `tasks` (`done`)")
            }
        }

        /** Versi 4 → 5: tab Disiplin (rutinitas, rencana, refleksi, jurnal dorongan, pesan, tanya niat). */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `habit_checks` (`habitId` INTEGER NOT NULL, `day` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`habitId`, `day`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_checks_habitId` ON `habit_checks` (`habitId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plan_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day` INTEGER NOT NULL, " +
                        "`text` TEXT NOT NULL, `done` INTEGER NOT NULL, `position` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_plan_items_day` ON `plan_items` (`day`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reflections` (`day` INTEGER NOT NULL, `rating` INTEGER NOT NULL, `note` TEXT NOT NULL, " +
                        "`savedAt` INTEGER NOT NULL, PRIMARY KEY(`day`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `urge_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, " +
                        "`feeling` TEXT NOT NULL, `note` TEXT NOT NULL, `packageName` TEXT)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_urge_logs_time` ON `urge_logs` (`time`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `self_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `intention_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, " +
                        "`packageName` TEXT NOT NULL, `reason` TEXT NOT NULL, `opened` INTEGER NOT NULL, `minutes` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_intention_events_time` ON `intention_events` (`time`)")
            }
        }

        /** Versi 5 → 6: pesan suara di Pengingat tugas. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `audioFile` TEXT")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `audioMs` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "lessaddiction.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
    }
}
