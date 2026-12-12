package id.asjelita.lessaddiction.domain.blocking

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

enum class BlockSource { MANUAL, QUICK, FOCUS, SCHEDULE }

data class SessionSpec(
    val id: Long,
    val kind: String,
    val startedAt: Long,
    val plannedEndAt: Long,
    val strict: Boolean,
    val apps: Set<String>,
)

data class ScheduleSpec(
    val id: Long,
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    val enabled: Boolean,
    val pausedUntil: Long?,
    val days: Set<Int>,
    val apps: Set<String>,
)

/** Semua masukan yang dibutuhkan untuk menentukan apa yang diblokir. */
data class BlockInputs(
    val manualOn: Boolean = false,
    val blocklist: Set<String> = emptySet(),
    val sessions: List<SessionSpec> = emptyList(),
    val schedules: List<ScheduleSpec> = emptyList(),
)

data class RunningSchedule(val spec: ScheduleSpec, val pausedUntil: Long?) {
    val paused: Boolean get() = pausedUntil != null
}

/** Keadaan blokir pada satu waktu tertentu. */
data class BlockState(
    val now: Long = 0,
    val blocked: Map<String, BlockSource> = emptyMap(),
    val manualOn: Boolean = false,
    val activeSession: SessionSpec? = null,
    val expiredSessions: List<SessionSpec> = emptyList(),
    val running: List<RunningSchedule> = emptyList(),
) {
    /** Mode Ketat terkunci selama sesi ketat berjalan. */
    val strictLocked: Boolean get() = activeSession?.strict == true
}

/**
 * Aturan blokir murni (tanpa Android), supaya mudah diuji:
 *  - sesi Blokir Cepat / fokus yang sedang berjalan,
 *  - jadwal yang sedang dalam jam aktifnya dan tidak dijeda,
 *  - saklar "Blokir sekarang".
 * Jadwal yang melewati tengah malam (mis. 22.00–06.00) dihitung dari hari mulainya.
 */
object BlockPolicy {

    fun evaluate(inputs: BlockInputs, now: Long, zone: ZoneId = ZoneId.systemDefault()): BlockState {
        val blocked = LinkedHashMap<String, BlockSource>()

        val active = inputs.sessions
            .filter { now >= it.startedAt && now < it.plannedEndAt }
            .maxByOrNull { it.startedAt }
        val expired = inputs.sessions.filter { now >= it.plannedEndAt }

        active?.let { s ->
            val src = if (s.kind == "FOCUS") BlockSource.FOCUS else BlockSource.QUICK
            s.apps.forEach { blocked.putIfAbsent(it, src) }
        }

        val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone)
        val running = inputs.schedules
            .filter { it.enabled && isInWindow(it, dt) }
            .map { RunningSchedule(it, it.pausedUntil?.takeIf { until -> until > now }) }
        running.filter { !it.paused }.forEach { r ->
            r.spec.apps.forEach { blocked.putIfAbsent(it, BlockSource.SCHEDULE) }
        }

        if (inputs.manualOn) inputs.blocklist.forEach { blocked.putIfAbsent(it, BlockSource.MANUAL) }

        return BlockState(
            now = now,
            blocked = blocked,
            manualOn = inputs.manualOn,
            activeSession = active,
            expiredSessions = expired,
            running = running,
        )
    }

    /** Apakah waktu [dt] berada dalam jam aktif jadwal pada hari yang dipilih. */
    fun isInWindow(s: ScheduleSpec, dt: LocalDateTime): Boolean {
        if (s.days.isEmpty()) return false
        val minute = dt.hour * 60 + dt.minute
        val today = dt.dayOfWeek.value
        val yesterday = dt.minusDays(1).dayOfWeek.value
        return when {
            s.startMinute == s.endMinute -> today in s.days // 24 jam penuh
            s.startMinute < s.endMinute -> today in s.days && minute >= s.startMinute && minute < s.endMinute
            else -> (today in s.days && minute >= s.startMinute) || (yesterday in s.days && minute < s.endMinute)
        }
    }
}
