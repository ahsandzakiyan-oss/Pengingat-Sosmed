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
}

@Dao
interface BlockEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: BlockEventEntity)

    @Query("SELECT COUNT(*) FROM block_events WHERE time >= :since")
    fun observeCountSince(since: Long): Flow<Int>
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
    open suspend fun save(s: ScheduleEntity, days: Set<Int>, apps: Set<String>): Long {
        val id = if (s.id == 0L) insert(s) else s.id.also { update(s) }
        clearDays(id)
        clearTargets(id)
        insertDays(days.map { ScheduleDayEntity(id, it) })
        insertTargets(apps.map { ScheduleTargetEntity(id, TargetKind.APP, it) })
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
    open suspend fun start(s: FocusSessionEntity, apps: Set<String>): Long {
        val id = insertSession(s)
        insertTargets(apps.map { SessionTargetEntity(id, TargetKind.APP, it) })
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
}
