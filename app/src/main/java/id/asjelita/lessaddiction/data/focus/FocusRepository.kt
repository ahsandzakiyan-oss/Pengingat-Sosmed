package id.asjelita.lessaddiction.data.focus

import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.db.FocusSessionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FocusRepository(private val db: AppDatabase) {

    suspend fun start(
        kind: String,
        minutes: Int,
        strict: Boolean,
        apps: Set<String>,
        sites: Set<String> = emptySet(),
        allowlistId: Long? = null,
    ): Long {
        val now = System.currentTimeMillis()
        return db.focus().start(
            FocusSessionEntity(
                kind = kind,
                startedAt = now,
                plannedEndAt = now + minutes * 60_000L,
                strict = strict,
                allowlistId = allowlistId,
            ),
            if (allowlistId != null) emptySet() else apps,
            sites,
        )
    }

    /** Selesai sesuai rencana. */
    suspend fun complete(id: Long, plannedEndAt: Long) = db.focus().finish(id, plannedEndAt, completed = true)

    /** Diakhiri lebih awal (biasa atau darurat): tercatat tidak selesai. */
    suspend fun endEarly(id: Long) = db.focus().finish(id, System.currentTimeMillis(), completed = false)

    /** Total waktu fokus (Blokir Cepat + sesi fokus) sejak [since], dihitung sampai sekarang. */
    fun focusMsSince(since: Long): Flow<List<FocusSessionEntity>> = db.focus().observeSince(since)

    companion object {
        fun totalMs(sessions: List<FocusSessionEntity>, since: Long, now: Long): Long =
            sessions.sumOf { s ->
                val start = maxOf(s.startedAt, since)
                val end = minOf(s.endedAt ?: now, s.plannedEndAt, now)
                (end - start).coerceAtLeast(0)
            }
    }
}
