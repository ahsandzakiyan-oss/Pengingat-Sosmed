package id.asjelita.lessaddiction.data.blocking

import id.asjelita.lessaddiction.data.block.BlockRepository
import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.db.TargetKind
import id.asjelita.lessaddiction.data.settings.SettingsRepository
import id.asjelita.lessaddiction.domain.blocking.BlockInputs
import id.asjelita.lessaddiction.domain.blocking.BlockPolicy
import id.asjelita.lessaddiction.domain.blocking.BlockState
import id.asjelita.lessaddiction.domain.blocking.ScheduleSpec
import id.asjelita.lessaddiction.domain.blocking.SessionSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Menggabungkan semua sumber blokir dari database dan pengaturan. */
class BlockingStateRepository(
    settings: SettingsRepository,
    blocks: BlockRepository,
    db: AppDatabase,
) {
    /** id daftar diizinkan → (nama, aplikasi). */
    private val allowlists: Flow<Map<Long, Pair<String, Set<String>>>> = db.allowlists().observeAll().map { list ->
        list.associate { it.list.id to (it.list.name to it.apps.map { a -> a.packageName }.toSet()) }
    }

    private val manualSites: Flow<Set<String>> = db.websites().observeAll().map { list ->
        list.filter { it.enabled }.map { it.domain }.toSet()
    }

    private val sessions: Flow<List<SessionSpec>> =
        combine(db.focus().observeOpen(), db.focus().observeOpenTargets(), allowlists) { list, targets, lists ->
            list.map { s ->
                val mine = targets.filter { it.sessionId == s.id }
                val allow = s.allowlistId?.let { lists[it] }
                SessionSpec(
                    id = s.id,
                    kind = s.kind,
                    startedAt = s.startedAt,
                    plannedEndAt = s.plannedEndAt,
                    strict = s.strict,
                    apps = mine.filter { it.kind == TargetKind.APP }.map { it.value }.toSet(),
                    sites = mine.filter { it.kind == TargetKind.WEBSITE }.map { it.value }.toSet(),
                    // Daftar yang sudah dihapus → tetap "semua kecuali" dengan daftar kosong (paling aman).
                    allowOnly = if (s.allowlistId != null) allow?.second ?: emptySet() else null,
                    allowlistName = allow?.first,
                )
            }
        }

    val schedules: Flow<List<ScheduleSpec>> = combine(db.schedules().observeAll(), allowlists) { list, lists ->
        list.map { d ->
            val allowId = d.schedule.allowlistId
            ScheduleSpec(
                id = d.schedule.id,
                name = d.schedule.name,
                startMinute = d.schedule.startMinute,
                endMinute = d.schedule.endMinute,
                enabled = d.schedule.enabled,
                pausedUntil = d.schedule.pausedUntil,
                days = d.days.map { it.dayOfWeek }.toSet(),
                apps = d.targets.filter { it.kind == TargetKind.APP }.map { it.value }.toSet(),
                sites = d.targets.filter { it.kind == TargetKind.WEBSITE }.map { it.value }.toSet(),
                allowlistId = allowId,
                allowOnly = allowId?.let { lists[it]?.second ?: emptySet() },
            )
        }
    }

    /** Masukan mentah; dievaluasi ulang dengan jam terkini kapan pun dibutuhkan. */
    val inputs: Flow<BlockInputs> =
        combine(settings.settings, blocks.enabledPackages, manualSites, sessions, schedules) { s, bl, ms, ses, sch ->
            BlockInputs(manualOn = s.blockingActive, blocklist = bl, manualSites = ms, sessions = ses, schedules = sch)
        }

    /** Keadaan blokir, diperbarui saat data berubah dan setiap [tickMs]. */
    fun state(tickMs: Long = 5_000): Flow<BlockState> =
        combine(inputs, ticker(tickMs)) { i, _ -> BlockPolicy.evaluate(i, System.currentTimeMillis()) }

    private fun ticker(ms: Long) = flow {
        while (true) {
            emit(Unit)
            delay(ms)
        }
    }
}
