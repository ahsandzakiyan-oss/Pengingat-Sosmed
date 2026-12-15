package id.asjelita.lessaddiction.ui.screens.discipline

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.data.db.HabitEntity
import id.asjelita.lessaddiction.data.db.PlanItemEntity
import id.asjelita.lessaddiction.data.db.ReflectionEntity
import id.asjelita.lessaddiction.data.db.SelfMessageEntity
import id.asjelita.lessaddiction.data.db.UrgeLogEntity
import id.asjelita.lessaddiction.data.discipline.DisciplineRepository
import id.asjelita.lessaddiction.domain.discipline.Feeling
import id.asjelita.lessaddiction.domain.discipline.HabitStats
import id.asjelita.lessaddiction.domain.discipline.IntentionReason
import id.asjelita.lessaddiction.domain.discipline.IntentionStats
import id.asjelita.lessaddiction.domain.discipline.IntentionSummary
import id.asjelita.lessaddiction.domain.discipline.UrgeStats
import id.asjelita.lessaddiction.domain.discipline.UrgeSummary
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.engine.Permissions
import id.asjelita.lessaddiction.engine.blocking.BlockAccessibilityService
import id.asjelita.lessaddiction.engine.discipline.PlanReminderReceiver
import id.asjelita.lessaddiction.ui.common.app
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class HabitRow(
    val habit: HabitEntity,
    val doneToday: Boolean,
    val streak: Int,
    /** 7 hari terakhir, dari 6 hari lalu sampai hari ini. */
    val week: List<Boolean>,
)

data class DisciplineUiState(
    val loading: Boolean = true,
    val today: Long = DisciplineRepository.today(),
    val habits: List<HabitRow> = emptyList(),
    val planToday: List<PlanItemEntity> = emptyList(),
    val planTomorrow: List<PlanItemEntity> = emptyList(),
    val reflectionToday: ReflectionEntity? = null,
    /** Refleksi 7 hari terakhir, per hari (null = tidak diisi), dari 6 hari lalu sampai hari ini. */
    val reflectionWeek: List<ReflectionEntity?> = List(7) { null },
    val urges: List<UrgeLogEntity> = emptyList(),
    val urgeSummary: UrgeSummary = UrgeSummary(0, emptyList(), emptyList()),
    val intention: IntentionSummary = IntentionSummary(0, 0, 0, 0),
    val messages: List<SelfMessageEntity> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val accessibilityOn: Boolean = false,
    val notificationsOn: Boolean = true,
)

private data class Part(
    val habits: List<HabitRow>,
    val plans: List<PlanItemEntity>,
    val reflections: List<ReflectionEntity>,
    val urges: List<UrgeLogEntity>,
    val intention: IntentionSummary,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DisciplineViewModel(private val app: Application, private val c: AppContainer) : ViewModel() {

    private val repo = c.discipline
    private val day = MutableStateFlow(DisciplineRepository.today())
    private val access = MutableStateFlow(BlockAccessibilityService.isEnabled(app) to Permissions.hasNotifications(app))

    private fun startOf(epochDay: Long): Long =
        LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val habitRows: Flow<List<HabitRow>> = day.flatMapLatest { d ->
        combine(repo.habits, repo.checksSince(d - 400)) { habits, checks ->
            val byHabit = checks.groupBy({ it.habitId }, { it.day })
            habits.map { h ->
                val days = byHabit[h.id].orEmpty().toSet()
                HabitRow(h, d in days, HabitStats.streak(days, d), HabitStats.lastWeek(days, d))
            }
        }
    }

    private val part: Flow<Part> = day.flatMapLatest { d ->
        combine(
            habitRows,
            repo.plans(d, d + 1),
            repo.reflections(d - 6),
            repo.urges(startOf(d - 6)),
            repo.intentions(startOf(d - 6)),
        ) { habits, plans, refl, urges, intents ->
            Part(
                habits = habits,
                plans = plans,
                reflections = refl,
                urges = urges,
                intention = IntentionStats.summarize(intents.map { Triple(IntentionReason.parse(it.reason), it.opened, it.minutes) }),
            )
        }
    }

    val state: StateFlow<DisciplineUiState> = combine(part, repo.messages, c.settings.settings, access, day) { p, msgs, s, acc, d ->
        val zone = ZoneId.systemDefault()
        DisciplineUiState(
            loading = false,
            today = d,
            habits = p.habits,
            planToday = p.plans.filter { it.day == d },
            planTomorrow = p.plans.filter { it.day == d + 1 },
            reflectionToday = p.reflections.firstOrNull { it.day == d },
            reflectionWeek = (6 downTo 0).map { back -> p.reflections.firstOrNull { it.day == d - back } },
            urges = p.urges,
            urgeSummary = UrgeStats.summarize(
                p.urges.map { Instant.ofEpochMilli(it.time).atZone(zone).hour to Feeling.parse(it.feeling) },
            ),
            intention = p.intention,
            messages = msgs,
            settings = s,
            accessibilityOn = acc.first,
            notificationsOn = acc.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DisciplineUiState())

    /** Dipanggil saat layar tampil lagi: hari bisa berganti dan izin bisa berubah. */
    fun refresh() {
        day.value = DisciplineRepository.today()
        access.value = BlockAccessibilityService.isEnabled(app) to Permissions.hasNotifications(app)
    }

    // ---------- Rutinitas ----------
    fun addHabit(name: String) = viewModelScope.launch { repo.addHabit(name) }
    fun renameHabit(id: Long, name: String) = viewModelScope.launch { repo.renameHabit(id, name) }
    fun deleteHabit(id: Long) = viewModelScope.launch { repo.deleteHabit(id) }
    fun setHabitDone(id: Long, done: Boolean) = viewModelScope.launch { repo.setHabitDone(id, done, day.value) }

    // ---------- Rencana ----------
    fun addPlan(tomorrow: Boolean, text: String) = viewModelScope.launch { repo.addPlan(day.value + if (tomorrow) 1 else 0, text) }
    fun editPlan(id: Long, text: String) = viewModelScope.launch { repo.editPlan(id, text) }
    fun setPlanDone(id: Long, done: Boolean) = viewModelScope.launch { repo.setPlanDone(id, done) }
    fun deletePlan(id: Long) = viewModelScope.launch { repo.deletePlan(id) }

    // ---------- Refleksi ----------
    fun saveReflection(rating: Int, note: String) = viewModelScope.launch { repo.saveReflection(day.value, rating, note) }

    // ---------- Jurnal dorongan ----------
    fun logUrge(feeling: Feeling, note: String) = viewModelScope.launch { repo.logUrge(feeling, note) }
    fun deleteUrge(id: Long) = viewModelScope.launch { repo.deleteUrge(id) }

    // ---------- Pesan ----------
    fun addMessage(text: String) = viewModelScope.launch { repo.addMessage(text) }
    fun editMessage(id: Long, text: String) = viewModelScope.launch { repo.editMessage(id, text) }
    fun deleteMessage(id: Long) = viewModelScope.launch { repo.deleteMessage(id) }

    // ---------- Pengaturan ----------
    fun setIntention(on: Boolean) = viewModelScope.launch { c.settings.setIntentionEnabled(on) }
    fun setIntentionPause(sec: Int) = viewModelScope.launch { c.settings.setIntentionPause(sec) }

    fun setPlanReminder(on: Boolean) = viewModelScope.launch {
        c.settings.setPlanReminder(on)
        PlanReminderReceiver.schedule(app, on, c.settings.current().planReminderMinute)
    }

    fun setPlanReminderMinute(minute: Int) = viewModelScope.launch {
        c.settings.setPlanReminderMinute(minute)
        val s = c.settings.current()
        PlanReminderReceiver.schedule(app, s.planReminderEnabled, minute)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val a = app()
                DisciplineViewModel(a, a.container)
            }
        }
    }
}
