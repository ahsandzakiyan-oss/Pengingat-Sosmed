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
    private val sessions: Flow<List<SessionSpec>> =
        combine(db.focus().observeOpen(), db.focus().observeOpenTargets()) { list, targets ->
            list.map { s ->
                SessionSpec(
                    id = s.id,
                    kind = s.kind,
                    startedAt = s.startedAt,
                    plannedEndAt = s.plannedEndAt,
                    strict = s.strict,
                    apps = targets.filter { it.sessionId == s.id && it.kind == TargetKind.APP }.map { it.value }.toSet(),
                )
            }
        }

    val schedules: Flow<List<ScheduleSpec>> = db.schedules().observeAll().map { list ->
        list.map { d ->
            ScheduleSpec(
                id = d.schedule.id,
                name = d.schedule.name,
                startMinute = d.schedule.startMinute,
                endMinute = d.schedule.endMinute,
                enabled = d.schedule.enabled,
                pausedUntil = d.schedule.pausedUntil,
                days = d.days.map { it.dayOfWeek }.toSet(),
                apps = d.targets.filter { it.kind == TargetKind.APP }.map { it.value }.toSet(),
            )
        }
    }

    /** Masukan mentah; dievaluasi ulang dengan jam terkini kapan pun dibutuhkan. */
    val inputs: Flow<BlockInputs> =
        combine(settings.settings, blocks.enabledPackages, sessions, schedules) { s, bl, ses, sch ->
            BlockInputs(manualOn = s.blockingActive, blocklist = bl, sessions = ses, schedules = sch)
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
