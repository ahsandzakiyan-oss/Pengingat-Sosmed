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
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun blockedApps(): BlockedAppDao
    abstract fun blockEvents(): BlockEventDao
    abstract fun schedules(): ScheduleDao
    abstract fun focus(): FocusDao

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

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "lessaddiction.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
