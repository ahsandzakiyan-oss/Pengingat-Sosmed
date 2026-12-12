package id.asjelita.lessaddiction.ui.screens.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.data.db.BlockEventEntity
import id.asjelita.lessaddiction.data.db.FocusSessionEntity
import id.asjelita.lessaddiction.data.db.UsageHistoryEntity
import id.asjelita.lessaddiction.data.focus.FocusRepository
import id.asjelita.lessaddiction.data.usage.UsageHistoryRecorder
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.domain.model.AppUsage
import id.asjelita.lessaddiction.domain.model.UsageSnapshot
import id.asjelita.lessaddiction.engine.analytics.UsageReader
import id.asjelita.lessaddiction.ui.common.container
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class Range(val days: Int) { DAY(1), WEEK(7), MONTH(30) }
enum class Metric { SCREEN, SOCIAL }

/** Satu batang grafik: [ms] null = tidak ada data untuk hari itu. */
data class DayBar(val day: Long, val ms: Long?, val isToday: Boolean)

data class BlockRow(val label: String, val time: Long, val source: String)

data class InsightsUiState(
    val loading: Boolean = true,
    val hasUsageAccess: Boolean = true,
    val range: Range = Range.WEEK,
    val metric: Metric = Metric.SCREEN,
    val today: UsageSnapshot = UsageSnapshot(),
    val bars: List<DayBar> = emptyList(),
    val totalMs: Long = 0,
    val avgMs: Long = 0,
    val topApps: List<AppUsage> = emptyList(),
    val focusMs: Long = 0,
    val sessionsCompleted: Int = 0,
    val sessionsTotal: Int = 0,
    val blockCount: Int = 0,
    val topBlocked: List<Pair<String, Int>> = emptyList(),
    val recentBlocks: List<BlockRow> = emptyList(),
    val historySince: Long? = null,
)

private data class Live(val access: Boolean, val today: UsageSnapshot, val settings: AppSettings)

private data class Recorded(
    val history: List<UsageHistoryEntity>,
    val sessions: List<FocusSessionEntity>,
    val blocks: List<BlockEventEntity>,
    val firstDay: Long?,
)

class InsightsViewModel(private val c: AppContainer) : ViewModel() {

    private val ticks = MutableStateFlow(0)
    private val range = MutableStateFlow(Range.WEEK)
    private val metric = MutableStateFlow(Metric.SCREEN)

    /** Pemakaian hari ini, dibaca ulang tiap menit. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val live: Flow<Live> = combine(c.settings.settings, ticks) { s, _ -> s }
        .flatMapLatest { s ->
            flow {
                while (true) {
                    val access = c.usageReader.hasAccess()
                    emit(Live(access, if (access) c.usageReader.readToday(s.socialApps) else UsageSnapshot(), s))
                    delay(60_000)
                }
            }
        }
        .flowOn(Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val recorded: Flow<Recorded> = range.flatMapLatest { r ->
        val from = fromFor(r)
        val todayStart = UsageReader.startOfToday()
        combine(
            c.database.usageHistory().observeRange(from, todayStart),
            c.database.focus().observeOverlapping(from),
            c.database.blockEvents().observeSince(from),
            c.database.usageHistory().observeFirstDay(),
        ) { h, s, b, f -> Recorded(h, s, b, f) }
    }

    val state: StateFlow<InsightsUiState> = combine(live, recorded, range, metric) { l, rec, r, m ->
        build(l, rec, r, m)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    init {
        viewModelScope.launch(Dispatchers.IO) { runCatching { c.usageHistory.backfill() } }
    }

    fun refresh() {
        ticks.value = ticks.value + 1
    }

    fun setRange(r: Range) {
        range.value = r
    }

    fun setMetric(m: Metric) {
        metric.value = m
    }

    private fun fromFor(r: Range): Long = UsageReader.startOfDay(LocalDate.now().minusDays((r.days - 1).toLong()))

    private fun build(l: Live, rec: Recorded, r: Range, m: Metric): InsightsUiState {
        val social = l.settings.socialApps
        val todayStart = UsageReader.startOfToday()
        val now = System.currentTimeMillis()
        val from = fromFor(r)

        // Per hari: dari riwayat tersimpan + hari ini (langsung dari Android).
        val byDay = rec.history.groupBy { it.day }
        val dates = (0 until r.days).map { LocalDate.now().minusDays((r.days - 1 - it).toLong()) }
        val bars = dates.map { date ->
            val day = UsageReader.startOfDay(date)
            if (day == todayStart) {
                DayBar(day, if (l.access) (if (m == Metric.SCREEN) l.today.screenTimeMs else l.today.socialMs) else null, true)
            } else {
                val rows = byDay[day]
                val value = rows?.let { list ->
                    if (m == Metric.SCREEN) {
                        list.firstOrNull { it.packageName == UsageHistoryRecorder.DAY_MARKER }?.durationMs
                            ?: list.filter { it.packageName != UsageHistoryRecorder.DAY_MARKER }.sumOf { it.durationMs }
                    } else {
                        list.filter { it.packageName in social }.sumOf { it.durationMs }
                    }
                }
                DayBar(day, value, false)
            }
        }
        val withData = bars.mapNotNull { it.ms }
        val total = withData.sum()

        // Aplikasi terbanyak dalam rentang
        val perApp = HashMap<String, Long>()
        rec.history.filter { it.packageName != UsageHistoryRecorder.DAY_MARKER }.forEach {
            perApp[it.packageName] = (perApp[it.packageName] ?: 0L) + it.durationMs
        }
        l.today.apps.forEach { perApp[it.packageName] = (perApp[it.packageName] ?: 0L) + it.durationMs }
        val top = perApp.entries
            .filter { m == Metric.SCREEN || it.key in social }
            .sortedByDescending { it.value }
            .take(8)
            .map { AppUsage(it.key, c.usageReader.labelFor(it.key), it.value, it.key in social) }

        // Dicatat LessAddiction
        val sessionsInRange = rec.sessions.filter { it.startedAt >= from }
        val blocksByPkg = rec.blocks.groupingBy { it.packageName }.eachCount()

        return InsightsUiState(
            loading = false,
            hasUsageAccess = l.access,
            range = r,
            metric = m,
            today = l.today,
            bars = bars,
            totalMs = total,
            avgMs = if (withData.isEmpty()) 0 else total / withData.size,
            topApps = top,
            focusMs = FocusRepository.totalMs(rec.sessions, from, now),
            sessionsCompleted = sessionsInRange.count { it.completed },
            sessionsTotal = sessionsInRange.count { it.endedAt != null || it.plannedEndAt > now },
            blockCount = rec.blocks.size,
            topBlocked = blocksByPkg.entries.sortedByDescending { it.value }.take(5)
                .map { c.usageReader.labelFor(it.key) to it.value },
            recentBlocks = rec.blocks.take(10).map { BlockRow(c.usageReader.labelFor(it.packageName), it.time, it.source) },
            historySince = rec.firstDay,
        )
    }

    companion object {
        val Factory = viewModelFactory { initializer { InsightsViewModel(container()) } }
    }
}
