package id.asjelita.lessaddiction.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Skema database LessAddiction. Semua tabel dibuat sekarang supaya fase berikutnya
 * tidak perlu mengubah struktur (dan data pengguna aman). Pengaturan aplikasi
 * disimpan di DataStore, bukan di tabel.
 */

/** Aplikasi di daftar blokir. [enabled] = aturan ini sedang dipakai atau tidak. */
@Entity(tableName = "blocked_apps")
data class BlockedAppEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val enabled: Boolean = true,
    val addedAt: Long,
)

/** Domain situs yang diblokir (dipakai di Fase 4). */
@Entity(tableName = "blocked_websites", indices = [Index(value = ["domain"], unique = true)])
data class BlockedWebsiteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val domain: String,
    val category: String = "",
    val enabled: Boolean = true,
    val addedAt: Long,
)

/** Jadwal blokir otomatis (Fase 3). Menit sejak tengah malam; end < start berarti melewati tengah malam. */
@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    val enabled: Boolean = true,
    val allowlistId: Long? = null,
    val createdAt: Long,
    /** Dijeda sampai waktu ini (epoch ms); null = tidak dijeda. Ditambah di versi database 2. */
    val pausedUntil: Long? = null,
)

/** Hari aktif jadwal. dayOfWeek: 1 = Senin … 7 = Minggu (ISO). */
@Entity(
    tableName = "schedule_days",
    primaryKeys = ["scheduleId", "dayOfWeek"],
    indices = [Index("scheduleId")],
    foreignKeys = [ForeignKey(entity = ScheduleEntity::class, parentColumns = ["id"], childColumns = ["scheduleId"], onDelete = ForeignKey.CASCADE)],
)
data class ScheduleDayEntity(val scheduleId: Long, val dayOfWeek: Int)

/** Target jadwal: aplikasi (kind = APP, value = paket) atau situs (kind = WEBSITE, value = domain). */
@Entity(
    tableName = "schedule_targets",
    primaryKeys = ["scheduleId", "kind", "value"],
    indices = [Index("scheduleId")],
    foreignKeys = [ForeignKey(entity = ScheduleEntity::class, parentColumns = ["id"], childColumns = ["scheduleId"], onDelete = ForeignKey.CASCADE)],
)
data class ScheduleTargetEntity(val scheduleId: Long, val kind: String, val value: String)

/** Daftar aplikasi yang tetap boleh dibuka saat blokir (Fase 4). */
@Entity(tableName = "allowlists")
data class AllowlistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "allowlist_apps",
    primaryKeys = ["allowlistId", "packageName"],
    indices = [Index("allowlistId")],
    foreignKeys = [ForeignKey(entity = AllowlistEntity::class, parentColumns = ["id"], childColumns = ["allowlistId"], onDelete = ForeignKey.CASCADE)],
)
data class AllowlistAppEntity(val allowlistId: Long, val packageName: String)

/** Sesi fokus / Blokir Cepat (Fase 3). kind: QUICK, FOCUS, SCHEDULE. */
@Entity(tableName = "focus_sessions", indices = [Index("startedAt")])
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val startedAt: Long,
    val plannedEndAt: Long,
    val endedAt: Long? = null,
    val strict: Boolean = false,
    val completed: Boolean = false,
    /** Bila diisi: blokir semua aplikasi kecuali daftar diizinkan ini (versi database 3). */
    val allowlistId: Long? = null,
)

/** Ringkasan pemakaian per hari per aplikasi, untuk grafik bulanan (Fase 5). day = awal hari (epoch ms). */
@Entity(tableName = "usage_history", primaryKeys = ["day", "packageName"])
data class UsageHistoryEntity(val day: Long, val packageName: String, val durationMs: Long)

/** Riwayat blokir: setiap kali layar blokir ditampilkan. source: MANUAL, QUICK, FOCUS, SCHEDULE. */
@Entity(tableName = "block_events", indices = [Index("time")])
data class BlockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val packageName: String,
    val source: String,
)

object TargetKind {
    const val APP = "APP"
    const val WEBSITE = "WEBSITE"
}

object SessionKind {
    const val QUICK = "QUICK"
    const val FOCUS = "FOCUS"
}

/** Target sesi Blokir Cepat / fokus (versi database 2). */
@Entity(
    tableName = "session_targets",
    primaryKeys = ["sessionId", "kind", "value"],
    indices = [Index("sessionId")],
    foreignKeys = [ForeignKey(entity = FocusSessionEntity::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE)],
)
data class SessionTargetEntity(val sessionId: Long, val kind: String, val value: String)

/** Riwayat jeda jadwal (versi database 2). */
@Entity(tableName = "pause_events")
data class PauseEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: Long,
    val scheduleName: String,
    val startedAt: Long,
    val plannedEndAt: Long,
    val endedAt: Long? = null,
)

/** Pengingat tugas yang ditulis pengguna (versi database 4). */
@Entity(tableName = "tasks", indices = [Index("done")])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val done: Boolean = false,
    val createdAt: Long,
    val doneAt: Long? = null,
    /** Nama file pesan suara di files/voice (versi database 6), atau null. */
    val audioFile: String? = null,
    @ColumnInfo(defaultValue = "0") val audioMs: Long = 0,
)

/* ---------- Tab Disiplin (versi database 5). Hari = epochDay (LocalDate.toEpochDay()). ---------- */

/** Kebiasaan harian yang ditulis pengguna, mis. "Belajar 1 jam". */
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int,
    val createdAt: Long,
)

/** Kebiasaan dicentang pada hari [day]. */
@Entity(
    tableName = "habit_checks",
    primaryKeys = ["habitId", "day"],
    indices = [Index("habitId")],
    foreignKeys = [ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
)
data class HabitCheckEntity(val habitId: Long, val day: Long)

/** Rencana untuk hari [day] (maksimal 3 per hari). */
@Entity(tableName = "plan_items", indices = [Index("day")])
data class PlanItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val text: String,
    val done: Boolean = false,
    val position: Int,
)

/** Refleksi malam. rating: 2 = berhasil, 1 = sebagian, 0 = belum. */
@Entity(tableName = "reflections")
data class ReflectionEntity(
    @PrimaryKey val day: Long,
    val rating: Int,
    val note: String,
    val savedAt: Long,
)

/** Jurnal dorongan: kapan ingin scroll dan apa yang dirasakan. */
@Entity(tableName = "urge_logs", indices = [Index("time")])
data class UrgeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val feeling: String,
    val note: String,
    val packageName: String? = null,
)

/** Pesan yang ditulis pengguna untuk dirinya sendiri. */
@Entity(tableName = "self_messages")
data class SelfMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val createdAt: Long,
)

/** Riwayat layar "Tanya niat": alasan, jadi dibuka atau tidak, dan berapa menit. */
@Entity(tableName = "intention_events", indices = [Index("time")])
data class IntentionEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val packageName: String,
    val reason: String,
    val opened: Boolean,
    val minutes: Int,
)
