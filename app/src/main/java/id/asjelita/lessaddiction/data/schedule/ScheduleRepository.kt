package id.asjelita.lessaddiction.data.schedule

import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.db.PauseEventEntity
import id.asjelita.lessaddiction.data.db.ScheduleEntity
import id.asjelita.lessaddiction.data.db.ScheduleWithDetails
import kotlinx.coroutines.flow.Flow

class ScheduleRepository(private val db: AppDatabase) {

    val pauses: Flow<List<PauseEventEntity>> = db.schedules().observePauses()

    suspend fun get(id: Long): ScheduleWithDetails? = db.schedules().get(id)

    suspend fun save(
        id: Long,
        name: String,
        startMinute: Int,
        endMinute: Int,
        enabled: Boolean,
        days: Set<Int>,
        apps: Set<String>,
        sites: Set<String> = emptySet(),
        allowlistId: Long? = null,
    ): Long {
        val existing = if (id != 0L) db.schedules().get(id)?.schedule else null
        val entity = ScheduleEntity(
            id = id,
            name = name.trim(),
            startMinute = startMinute,
            endMinute = endMinute,
            enabled = enabled,
            allowlistId = allowlistId,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            pausedUntil = existing?.pausedUntil,
        )
        return db.schedules().save(entity, days, if (allowlistId != null) emptySet() else apps, sites)
    }

    suspend fun delete(id: Long) = db.schedules().delete(id)

    suspend fun setEnabled(id: Long, on: Boolean) = db.schedules().setEnabled(id, on)

    suspend fun pause(id: Long, name: String, minutes: Int) {
        val now = System.currentTimeMillis()
        val until = now + minutes * 60_000L
        db.schedules().endOpenPauses(id, now)
        db.schedules().setPausedUntil(id, until)
        db.schedules().insertPause(PauseEventEntity(scheduleId = id, scheduleName = name, startedAt = now, plannedEndAt = until))
    }

    suspend fun resume(id: Long) {
        db.schedules().setPausedUntil(id, null)
        db.schedules().endOpenPauses(id, System.currentTimeMillis())
    }
}
