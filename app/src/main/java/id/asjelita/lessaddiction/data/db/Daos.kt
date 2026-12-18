package id.asjelita.lessaddiction.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedAppDao {
    @Query("SELECT * FROM blocked_apps ORDER BY label COLLATE NOCASE")
    fun observeAll(): Flow<List<BlockedAppEntity>>

    @Query("SELECT packageName FROM blocked_apps WHERE enabled = 1")
    fun observeEnabledPackages(): Flow<List<String>>

    @Upsert
    suspend fun upsert(apps: List<BlockedAppEntity>)

    @Query("UPDATE blocked_apps SET enabled = :enabled WHERE packageName = :pkg")
    suspend fun setEnabled(pkg: String, enabled: Boolean)

    @Query("DELETE FROM blocked_apps WHERE packageName = :pkg")
    suspend fun delete(pkg: String)

    @Query("DELETE FROM blocked_apps")
    suspend fun clear()
}

@Dao
interface BlockEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: BlockEventEntity)

    @Query("SELECT COUNT(*) FROM block_events WHERE time >= :since")
    fun observeCountSince(since: Long): Flow<Int>

    @Query("SELECT * FROM block_events WHERE time >= :since ORDER BY time DESC LIMIT 2000")
    fun observeSince(since: Long): Flow<List<BlockEventEntity>>

    /** Riwayat blokir disimpan 90 hari. */
    @Query("DELETE FROM block_events WHERE time < :before")
    suspend fun deleteBefore(before: Long)
}

@Dao
interface UsageHistoryDao {
    @Upsert
    suspend fun upsert(rows: List<UsageHistoryEntity>)

    @Query("SELECT COUNT(*) FROM usage_history WHERE day = :day")
    suspend fun countDay(day: Long): Int

    @Query("SELECT * FROM usage_history WHERE day >= :from AND day < :to")
    fun observeRange(from: Long, to: Long): Flow<List<UsageHistoryEntity>>

    @Query("SELECT MIN(day) FROM usage_history")
    fun observeFirstDay(): Flow<Long?>

    /** Riwayat pemakaian disimpan 400 hari. */
    @Query("DELETE FROM usage_history WHERE day < :before")
    suspend fun deleteBefore(before: Long)
}

data class ScheduleWithDetails(
    @androidx.room.Embedded val schedule: ScheduleEntity,
    @androidx.room.Relation(parentColumn = "id", entityColumn = "scheduleId")
    val days: List<ScheduleDayEntity>,
    @androidx.room.Relation(parentColumn = "id", entityColumn = "scheduleId")
    val targets: List<ScheduleTargetEntity>,
)

@Dao
abstract class ScheduleDao {
    @androidx.room.Transaction
    @Query("SELECT * FROM schedules ORDER BY startMinute, name")
    abstract fun observeAll(): Flow<List<ScheduleWithDetails>>

    @androidx.room.Transaction
    @Query("SELECT * FROM schedules WHERE id = :id")
    abstract suspend fun get(id: Long): ScheduleWithDetails?

    @Insert
    abstract suspend fun insert(s: ScheduleEntity): Long

    @androidx.room.Update
    abstract suspend fun update(s: ScheduleEntity)

    @Query("DELETE FROM schedules WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("DELETE FROM schedules")
    abstract suspend fun clear()

    @Query("DELETE FROM schedule_days WHERE scheduleId = :id")
    abstract suspend fun clearDays(id: Long)

    @Query("DELETE FROM schedule_targets WHERE scheduleId = :id")
    abstract suspend fun clearTargets(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertDays(days: List<ScheduleDayEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertTargets(targets: List<ScheduleTargetEntity>)

    @Query("UPDATE schedules SET enabled = :on WHERE id = :id")
    abstract suspend fun setEnabled(id: Long, on: Boolean)

    @Query("UPDATE schedules SET pausedUntil = :until WHERE id = :id")
    abstract suspend fun setPausedUntil(id: Long, until: Long?)

    @Insert
    abstract suspend fun insertPause(p: PauseEventEntity): Long

    @Query("UPDATE pause_events SET endedAt = :at WHERE scheduleId = :id AND endedAt IS NULL")
    abstract suspend fun endOpenPauses(id: Long, at: Long)

    @Query("SELECT * FROM pause_events ORDER BY startedAt DESC LIMIT 20")
    abstract fun observePauses(): Flow<List<PauseEventEntity>>

    /** Simpan jadwal beserta hari dan aplikasinya dalam satu transaksi. */
    @androidx.room.Transaction
    open suspend fun save(s: ScheduleEntity, days: Set<Int>, apps: Set<String>, sites: Set<String>): Long {
        val id = if (s.id == 0L) insert(s) else s.id.also { update(s) }
        clearDays(id)
        clearTargets(id)
        insertDays(days.map { ScheduleDayEntity(id, it) })
        insertTargets(
            apps.map { ScheduleTargetEntity(id, TargetKind.APP, it) } +
                sites.map { ScheduleTargetEntity(id, TargetKind.WEBSITE, it) },
        )
        return id
    }
}

@Dao
abstract class FocusDao {
    @Insert
    abstract suspend fun insertSession(s: FocusSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertTargets(t: List<SessionTargetEntity>)

    @androidx.room.Transaction
    open suspend fun start(s: FocusSessionEntity, apps: Set<String>, sites: Set<String>): Long {
        val id = insertSession(s)
        insertTargets(
            apps.map { SessionTargetEntity(id, TargetKind.APP, it) } +
                sites.map { SessionTargetEntity(id, TargetKind.WEBSITE, it) },
        )
        return id
    }

    @Query("SELECT * FROM focus_sessions WHERE endedAt IS NULL ORDER BY startedAt DESC")
    abstract fun observeOpen(): Flow<List<FocusSessionEntity>>

    @Query("SELECT t.* FROM session_targets t INNER JOIN focus_sessions s ON s.id = t.sessionId WHERE s.endedAt IS NULL")
    abstract fun observeOpenTargets(): Flow<List<SessionTargetEntity>>

    @Query("UPDATE focus_sessions SET endedAt = :at, completed = :completed WHERE id = :id AND endedAt IS NULL")
    abstract suspend fun finish(id: Long, at: Long, completed: Boolean)

    @Query("SELECT * FROM focus_sessions WHERE startedAt >= :since OR endedAt IS NULL")
    abstract fun observeSince(since: Long): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE plannedEndAt >= :since ORDER BY startedAt DESC")
    abstract fun observeOverlapping(since: Long): Flow<List<FocusSessionEntity>>
}

@Dao
interface WebsiteDao {
    @Query("SELECT * FROM blocked_websites ORDER BY category COLLATE NOCASE, domain")
    fun observeAll(): Flow<List<BlockedWebsiteEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(site: BlockedWebsiteEntity): Long

    @androidx.room.Update(onConflict = OnConflictStrategy.IGNORE)
    suspend fun update(site: BlockedWebsiteEntity)

    @Query("UPDATE blocked_websites SET enabled = :on WHERE id = :id")
    suspend fun setEnabled(id: Long, on: Boolean)

    @Query("DELETE FROM blocked_websites WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM blocked_websites")
    suspend fun clear()
}

data class AllowlistWithApps(
    @androidx.room.Embedded val list: AllowlistEntity,
    @androidx.room.Relation(parentColumn = "id", entityColumn = "allowlistId")
    val apps: List<AllowlistAppEntity>,
)

@Dao
abstract class AllowlistDao {
    @androidx.room.Transaction
    @Query("SELECT * FROM allowlists ORDER BY name COLLATE NOCASE")
    abstract fun observeAll(): Flow<List<AllowlistWithApps>>

    @androidx.room.Transaction
    @Query("SELECT * FROM allowlists WHERE id = :id")
    abstract suspend fun get(id: Long): AllowlistWithApps?

    @Insert
    abstract suspend fun insert(list: AllowlistEntity): Long

    @androidx.room.Update
    abstract suspend fun update(list: AllowlistEntity)

    @Query("DELETE FROM allowlists WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("DELETE FROM allowlists")
    abstract suspend fun clear()

    @Query("UPDATE schedules SET allowlistId = NULL WHERE allowlistId = :id")
    abstract suspend fun detachFromSchedules(id: Long)

    @Query("DELETE FROM allowlist_apps WHERE allowlistId = :id")
    abstract suspend fun clearApps(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertApps(apps: List<AllowlistAppEntity>)

    @androidx.room.Transaction
    open suspend fun save(list: AllowlistEntity, apps: Set<String>): Long {
        val id = if (list.id == 0L) insert(list) else list.id.also { update(list) }
        clearApps(id)
        insertApps(apps.map { AllowlistAppEntity(id, it) })
        return id
    }

    @androidx.room.Transaction
    open suspend fun remove(id: Long) {
        detachFromSchedules(id)
        delete(id)
    }
}

@Dao
interface TaskDao {
    /** Belum selesai dulu (urut ditambahkan), lalu yang selesai (terbaru dulu). */
    @Query("SELECT * FROM tasks ORDER BY done, CASE WHEN done = 0 THEN createdAt END, doneAt DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE done = 0 ORDER BY createdAt")
    suspend fun open(): List<TaskEntity>

    @Insert
    suspend fun insert(task: TaskEntity): Long

    @Query("UPDATE tasks SET text = :text WHERE id = :id")
    suspend fun setText(id: Long, text: String)

    @Query("UPDATE tasks SET done = :done, doneAt = :at WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean, at: Long?)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM tasks WHERE done = 1")
    suspend fun clearDone()

    @Query("DELETE FROM tasks")
    suspend fun clear()

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): TaskEntity?

    @Query("UPDATE tasks SET audioFile = NULL, audioMs = 0 WHERE id = :id")
    suspend fun clearAudio(id: Long)

    @Query("SELECT audioFile FROM tasks WHERE audioFile IS NOT NULL")
    suspend fun audioFiles(): List<String>

    @Query("SELECT audioFile FROM tasks WHERE done = 1 AND audioFile IS NOT NULL")
    suspend fun doneAudioFiles(): List<String>
}

@Dao
interface DisciplineDao {
    // ---------- Rutinitas ----------
    @Query("SELECT * FROM habits ORDER BY position, id")
    fun observeHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits ORDER BY position, id")
    suspend fun habits(): List<HabitEntity>

    @Query("SELECT * FROM habit_checks WHERE day >= :from")
    fun observeChecks(from: Long): Flow<List<HabitCheckEntity>>

    @Query("SELECT habitId FROM habit_checks WHERE day = :day")
    suspend fun checkedOn(day: Long): List<Long>

    @Query("SELECT COALESCE(MAX(position), -1) FROM habits")
    suspend fun maxHabitPosition(): Int

    @Query("SELECT COUNT(*) FROM habits")
    suspend fun habitCount(): Int

    @Insert
    suspend fun insertHabit(h: HabitEntity): Long

    @Query("UPDATE habits SET name = :name WHERE id = :id")
    suspend fun renameHabit(id: Long, name: String)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteHabit(id: Long)

    @Query("DELETE FROM habits")
    suspend fun clearHabits()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCheck(c: HabitCheckEntity): Long

    @Query("DELETE FROM habit_checks WHERE habitId = :habitId AND day = :day")
    suspend fun deleteCheck(habitId: Long, day: Long): Int

    // ---------- Rencana ----------
    @Query("SELECT * FROM plan_items WHERE day >= :from AND day <= :to ORDER BY day, position, id")
    fun observePlans(from: Long, to: Long): Flow<List<PlanItemEntity>>

    @Query("SELECT * FROM plan_items WHERE day = :day ORDER BY position, id")
    suspend fun plansFor(day: Long): List<PlanItemEntity>

    @Insert
    suspend fun insertPlan(p: PlanItemEntity): Long

    @Query("UPDATE plan_items SET text = :text WHERE id = :id")
    suspend fun setPlanText(id: Long, text: String)

    @Query("UPDATE plan_items SET done = :done WHERE id = :id")
    suspend fun setPlanDone(id: Long, done: Boolean)

    @Query("DELETE FROM plan_items WHERE id = :id")
    suspend fun deletePlan(id: Long)

    // ---------- Refleksi ----------
    @Query("SELECT * FROM reflections WHERE day >= :from ORDER BY day DESC")
    fun observeReflections(from: Long): Flow<List<ReflectionEntity>>

    @Upsert
    suspend fun upsertReflection(r: ReflectionEntity)

    // ---------- Jurnal dorongan ----------
    @Query("SELECT * FROM urge_logs WHERE time >= :since ORDER BY time DESC")
    fun observeUrges(since: Long): Flow<List<UrgeLogEntity>>

    @Insert
    suspend fun insertUrge(u: UrgeLogEntity): Long

    @Query("DELETE FROM urge_logs WHERE id = :id")
    suspend fun deleteUrge(id: Long)

    @Query("DELETE FROM urge_logs WHERE time < :before")
    suspend fun deleteUrgesBefore(before: Long)

    // ---------- Pesan untuk diri sendiri ----------
    @Query("SELECT * FROM self_messages ORDER BY createdAt, id")
    fun observeMessages(): Flow<List<SelfMessageEntity>>

    @Query("SELECT * FROM self_messages ORDER BY createdAt, id")
    suspend fun messages(): List<SelfMessageEntity>

    @Query("SELECT COUNT(*) FROM self_messages")
    suspend fun messageCount(): Int

    @Insert
    suspend fun insertMessage(m: SelfMessageEntity): Long

    @Query("UPDATE self_messages SET text = :text WHERE id = :id")
    suspend fun setMessageText(id: Long, text: String)

    @Query("DELETE FROM self_messages WHERE id = :id")
    suspend fun deleteMessage(id: Long)

    @Query("DELETE FROM self_messages")
    suspend fun clearMessages()

    // ---------- Tanya niat ----------
    @Query("SELECT * FROM intention_events WHERE time >= :since ORDER BY time DESC")
    fun observeIntentions(since: Long): Flow<List<IntentionEventEntity>>

    @Insert
    suspend fun insertIntention(e: IntentionEventEntity): Long

    @Query("DELETE FROM intention_events WHERE time < :before")
    suspend fun deleteIntentionsBefore(before: Long)
}
