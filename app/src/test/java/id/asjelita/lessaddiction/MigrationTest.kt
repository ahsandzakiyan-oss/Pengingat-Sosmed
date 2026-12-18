package id.asjelita.lessaddiction

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.db.ScheduleEntity
import id.asjelita.lessaddiction.data.db.TaskEntity
import id.asjelita.lessaddiction.data.db.HabitCheckEntity
import id.asjelita.lessaddiction.data.db.HabitEntity
import id.asjelita.lessaddiction.data.db.IntentionEventEntity
import id.asjelita.lessaddiction.data.db.PlanItemEntity
import id.asjelita.lessaddiction.data.db.ReflectionEntity
import id.asjelita.lessaddiction.data.db.SelfMessageEntity
import id.asjelita.lessaddiction.data.db.UrgeLogEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Memastikan pembaruan database dari versi 1 (Fase 2) ke versi terbaru berjalan tanpa
 * kehilangan data, persis seperti yang terjadi di HP pengguna saat memasang update.
 * Room memeriksa skema hasil migrasi; bila tidak cocok, tes ini gagal.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    private val v1Schema = listOf(
        "CREATE TABLE IF NOT EXISTS `blocked_apps` (`packageName` TEXT NOT NULL, `label` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`packageName`))",
        "CREATE TABLE IF NOT EXISTS `blocked_websites` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `domain` TEXT NOT NULL, `category` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_blocked_websites_domain` ON `blocked_websites` (`domain`)",
        "CREATE TABLE IF NOT EXISTS `schedules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `startMinute` INTEGER NOT NULL, `endMinute` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `allowlistId` INTEGER, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `schedule_days` (`scheduleId` INTEGER NOT NULL, `dayOfWeek` INTEGER NOT NULL, PRIMARY KEY(`scheduleId`, `dayOfWeek`), FOREIGN KEY(`scheduleId`) REFERENCES `schedules`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_schedule_days_scheduleId` ON `schedule_days` (`scheduleId`)",
        "CREATE TABLE IF NOT EXISTS `schedule_targets` (`scheduleId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`scheduleId`, `kind`, `value`), FOREIGN KEY(`scheduleId`) REFERENCES `schedules`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_schedule_targets_scheduleId` ON `schedule_targets` (`scheduleId`)",
        "CREATE TABLE IF NOT EXISTS `allowlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `allowlist_apps` (`allowlistId` INTEGER NOT NULL, `packageName` TEXT NOT NULL, PRIMARY KEY(`allowlistId`, `packageName`), FOREIGN KEY(`allowlistId`) REFERENCES `allowlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_allowlist_apps_allowlistId` ON `allowlist_apps` (`allowlistId`)",
        "CREATE TABLE IF NOT EXISTS `focus_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `plannedEndAt` INTEGER NOT NULL, `endedAt` INTEGER, `strict` INTEGER NOT NULL, `completed` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_focus_sessions_startedAt` ON `focus_sessions` (`startedAt`)",
        "CREATE TABLE IF NOT EXISTS `usage_history` (`day` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, PRIMARY KEY(`day`, `packageName`))",
        "CREATE TABLE IF NOT EXISTS `block_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `source` TEXT NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_block_events_time` ON `block_events` (`time`)",
    )

    @Test
    fun migratesFromVersion1KeepingData() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        ctx.deleteDatabase(name)
        val file = ctx.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            v1Schema.forEach { db.execSQL(it) }
            db.execSQL("INSERT INTO blocked_apps VALUES ('com.zhiliaoapp.musically', 'TikTok', 1, 1)")
            db.execSQL("INSERT INTO focus_sessions (kind, startedAt, plannedEndAt, endedAt, strict, completed) VALUES ('QUICK', 1, 2, 2, 0, 1)")
            db.version = 1
        }

        val room = Room.databaseBuilder(ctx, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6)
            .allowMainThreadQueries()
            .build()
        try {
            val apps = room.blockedApps().observeAll().first()
            assertEquals(listOf("com.zhiliaoapp.musically"), apps.map { it.packageName })

            // Kolom baru bisa dipakai
            val id = room.schedules().save(
                ScheduleEntity(name = "Kerja", startMinute = 480, endMinute = 960, createdAt = 1),
                days = setOf(1, 2),
                apps = setOf("com.zhiliaoapp.musically"),
                sites = setOf("youtube.com"),
            )
            val saved = room.schedules().get(id)!!
            assertNull(saved.schedule.pausedUntil)
            assertEquals(2, saved.targets.size) // 1 aplikasi + 1 situs
            assertEquals(1, room.focus().observeSince(0).first().size)

            // Tabel pengingat tugas (versi 4)
            room.tasks().insert(TaskEntity(text = "Balas email", createdAt = 1))
            assertEquals(listOf("Balas email"), room.tasks().open().map { it.text })

            // Pesan suara (versi 6)
            val voiceId = room.tasks().insert(TaskEntity(text = "Pesan suara", createdAt = 2, audioFile = "vn_123.m4a", audioMs = 4_200))
            assertEquals(listOf("vn_123.m4a"), room.tasks().audioFiles())
            assertEquals(4_200L, room.tasks().get(voiceId)!!.audioMs)
            room.tasks().clearAudio(voiceId)
            assertEquals(emptyList<String>(), room.tasks().audioFiles())

            // Tabel Disiplin (versi 5)
            val dz = room.discipline()
            val habitId = dz.insertHabit(HabitEntity(name = "Belajar 1 jam", position = 0, createdAt = 1))
            dz.insertCheck(HabitCheckEntity(habitId, 20_000))
            assertEquals(listOf(habitId), dz.checkedOn(20_000))
            dz.deleteHabit(habitId) // centang ikut terhapus (cascade)
            assertEquals(emptyList<Long>(), dz.checkedOn(20_000))
            dz.insertPlan(PlanItemEntity(day = 20_001, text = "Kerjakan PR", position = 0))
            assertEquals(1, dz.plansFor(20_001).size)
            dz.upsertReflection(ReflectionEntity(20_000, 2, "", 1))
            dz.insertUrge(UrgeLogEntity(time = 5, feeling = "BORED", note = ""))
            dz.insertMessage(SelfMessageEntity(text = "Kamu bisa", createdAt = 1))
            dz.insertIntention(IntentionEventEntity(time = 5, packageName = "com.google.android.youtube", reason = "BORED", opened = false, minutes = 0))
            assertEquals(1, dz.observeUrges(0).first().size)
            assertEquals(1, dz.observeIntentions(0).first().size)
            assertEquals(1, dz.observeReflections(0).first().size)
        } finally {
            room.close()
        }
    }

    @Test
    fun freshInstallOpens() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.deleteDatabase("fresh-test.db")
        val room = Room.databaseBuilder(ctx, AppDatabase::class.java, "fresh-test.db").allowMainThreadQueries().build()
        try {
            assertEquals(0, room.blockedApps().observeAll().first().size)
        } finally {
            room.close()
        }
    }
}
