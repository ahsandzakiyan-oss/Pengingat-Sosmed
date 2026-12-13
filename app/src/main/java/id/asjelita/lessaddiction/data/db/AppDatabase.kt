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
    ],
    version = 4,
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

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "lessaddiction.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
