package id.asjelita.lessaddiction.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun blockedApps(): BlockedAppDao
    abstract fun blockEvents(): BlockEventDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "lessaddiction.db").build()
    }
}
