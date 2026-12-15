package id.asjelita.lessaddiction.engine.discipline

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.asjelita.lessaddiction.LessAddictionApp
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.discipline.Feeling
import id.asjelita.lessaddiction.domain.discipline.IntentionPass
import id.asjelita.lessaddiction.domain.discipline.IntentionPrompt
import id.asjelita.lessaddiction.domain.discipline.IntentionReason
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.data.discipline.DisciplineRepository
import id.asjelita.lessaddiction.ui.components.ChoiceRow
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.theme.La
import id.asjelita.lessaddiction.ui.theme.LessAddictionTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Izin membuka aplikasi sosmed setelah menjawab "Tanya niat". Hanya di memori; hilang saat HP dinyalakan ulang. */
object IntentionPasses {
    private val passes = ConcurrentHashMap<String, IntentionPass>()

    fun get(pkg: String): IntentionPass? = passes[pkg]

    fun grant(pkg: String, reason: IntentionReason, minutes: Int) {
        passes[pkg] = IntentionPass(System.currentTimeMillis() + minutes * 60_000L, reason, minutes)
    }

    fun clear(pkg: String) {
        passes.remove(pkg)
    }
}

private enum class Step { PAUSE, ASK, FEEL, ALTERNATIVES, DURATION, TIME_UP }

/** Yang ditampilkan untuk mengingatkan: pesan dari diri sendiri, rencana hari ini, dan saran pengganti. */
private data class Reminders(
    val message: String? = null,
    val plan: List<Pair<String, Boolean>> = emptyList(),
    val suggestions: List<String> = emptyList(),
)

/**
 * Layar "Tanya niat": jeda napas, lalu pertanyaan "mau ngapain?" sebelum aplikasi sosmed terbuka.
 * Bila jawabannya "cuma bosan", perasaan dicatat di jurnal dorongan dan ditawarkan hal lain dulu.
 * Bila tetap dibuka, pengguna memilih berapa lama; setelah habis, layar ini muncul lagi.
 */
class IntentionActivity : ComponentActivity() {

    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var decided = false
    private var pkg = ""
    private var chosenReason: IntentionReason? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = skip()
        })
        val c = (application as LessAddictionApp).container
        pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        val mode = runCatching { IntentionPrompt.valueOf(intent.getStringExtra(EXTRA_MODE).orEmpty()) }.getOrDefault(IntentionPrompt.OPEN)
        val label = c.usageReader.labelFor(pkg)
        val previous = IntentionPasses.get(pkg)

        setContent {
            val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            var reminders by remember { mutableStateOf(Reminders()) }
            val generic = listOf(
                stringResource(R.string.intent_alt_water),
                stringResource(R.string.intent_alt_stretch),
                stringResource(R.string.intent_alt_outside),
            )
            LaunchedEffect(Unit) {
                reminders = loadReminders(generic)
            }
            LessAddictionTheme(settings.themeMode) {
                IntentionScreen(
                    label = label,
                    mode = mode,
                    previous = previous,
                    pauseSec = settings.intentionPauseSec,
                    reminders = reminders,
                    onReason = { chosenReason = it },
                    onFeeling = { f -> io.launch { runCatching { c.discipline.logUrge(f, pkg = pkg) } } },
                    onOpen = { reason, minutes -> open(reason, minutes) },
                    onSkip = { skip() },
                )
            }
        }
    }

    private suspend fun loadReminders(generic: List<String>): Reminders {
        val c = (application as LessAddictionApp).container
        return runCatching {
            val day = DisciplineRepository.today()
            val plan = c.discipline.plansFor(day)
            val habits = c.discipline.habitsToday().filter { !it.done }.map { it.habit.name }
            val tasks = if (c.settings.current().showTasksInPopups) c.tasks.open().map { it.text } else emptyList()
            val todo = (plan.filter { !it.done }.map { it.text } + habits + tasks).distinct().take(3)
            Reminders(
                message = c.discipline.pickMessage(),
                plan = plan.map { it.text to it.done },
                suggestions = todo.ifEmpty { generic },
            )
        }.getOrDefault(Reminders(suggestions = generic))
    }

    private fun open(reason: IntentionReason, minutes: Int) {
        if (decided) return
        decided = true
        IntentionPasses.grant(pkg, reason, minutes)
        val c = (application as LessAddictionApp).container
        io.launch { runCatching { c.discipline.logIntention(pkg, reason, opened = true, minutes = minutes) } }
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) runCatching { startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        finish()
    }

    private fun skip() {
        if (!decided) {
            decided = true
            IntentionPasses.clear(pkg)
            val c = (application as LessAddictionApp).container
            val reason = chosenReason
            io.launch { runCatching { c.discipline.logIntention(pkg, reason, opened = false, minutes = 0) } }
        }
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_MODE = "mode"

        fun show(ctx: Context, pkg: String, mode: IntentionPrompt) {
            ctx.startActivity(
                Intent(ctx, IntentionActivity::class.java)
                    .putExtra(EXTRA_PKG, pkg)
                    .putExtra(EXTRA_MODE, mode.name)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
                    ),
            )
        }
    }
}

private val DURATIONS = listOf(5, 10, 15, 30)

@Composable
private fun IntentionScreen(
    label: String,
    mode: IntentionPrompt,
    previous: IntentionPass?,
    pauseSec: Int,
    reminders: Reminders,
    onReason: (IntentionReason) -> Unit,
    onFeeling: (Feeling) -> Unit,
    onOpen: (IntentionReason, Int) -> Unit,
    onSkip: () -> Unit,
) {
    var step by remember { mutableStateOf(if (mode == IntentionPrompt.TIME_UP) Step.TIME_UP else Step.PAUSE) }
    var reason by remember { mutableStateOf(IntentionReason.BREAK) }
    var minutes by remember { mutableIntStateOf(10) }

    Box(
        Modifier
            .fillMaxSize()
            .background(La.colors.background)
            .systemBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (step) {
            Step.PAUSE -> {
                var left by remember { mutableIntStateOf(pauseSec) }
                // Dimulai ulang bila pengaturan lama jeda baru selesai dibaca.
                LaunchedEffect(pauseSec) {
                    left = pauseSec
                    while (left > 0) {
                        delay(1_000)
                        left--
                    }
                    step = Step.ASK
                }
                Spacer(Modifier.height(24.dp))
                BreathingCircle(left)
                Spacer(Modifier.height(28.dp))
                Title(stringResource(R.string.intent_breathe_title))
                Spacer(Modifier.height(6.dp))
                Subtitle(stringResource(R.string.intent_breathe_desc, label))
                RemindersBlock(reminders, showPlan = true)
                Spacer(Modifier.height(24.dp))
                LaButton(stringResource(R.string.intent_cancel), onClick = onSkip, primary = false, modifier = Modifier.fillMaxWidth())
            }

            Step.ASK -> {
                Title(stringResource(R.string.intent_ask_title, label))
                Spacer(Modifier.height(6.dp))
                Subtitle(stringResource(R.string.intent_ask_desc))
                Spacer(Modifier.height(24.dp))
                listOf(
                    IntentionReason.SEARCH to R.string.intent_reason_search,
                    IntentionReason.MESSAGE to R.string.intent_reason_message,
                    IntentionReason.BREAK to R.string.intent_reason_break,
                    IntentionReason.BORED to R.string.intent_reason_bored,
                ).forEach { (r, text) ->
                    LaButton(
                        stringResource(text),
                        onClick = {
                            reason = r
                            onReason(r)
                            step = if (r == IntentionReason.BORED) Step.FEEL else Step.DURATION
                        },
                        primary = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(14.dp))
                LaButton(stringResource(R.string.intent_cancel), onClick = onSkip, modifier = Modifier.fillMaxWidth())
            }

            Step.FEEL -> {
                Title(stringResource(R.string.intent_feel_title))
                Spacer(Modifier.height(6.dp))
                Subtitle(stringResource(R.string.intent_feel_desc))
                Spacer(Modifier.height(22.dp))
                FeelingGrid { f ->
                    onFeeling(f)
                    step = Step.ALTERNATIVES
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.btn_skip),
                    style = MaterialTheme.typography.labelLarge,
                    color = La.colors.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { step = Step.ALTERNATIVES }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }

            Step.ALTERNATIVES -> {
                Title(stringResource(R.string.intent_alt_title))
                Spacer(Modifier.height(6.dp))
                Subtitle(stringResource(R.string.intent_alt_desc))
                Spacer(Modifier.height(20.dp))
                LaCard {
                    reminders.suggestions.forEachIndexed { i, s ->
                        if (i > 0) Spacer(Modifier.height(10.dp))
                        Text("○  $s", style = MaterialTheme.typography.bodyLarge, color = La.colors.textPrimary)
                    }
                }
                RemindersBlock(reminders, showPlan = false)
                Spacer(Modifier.height(24.dp))
                LaButton(stringResource(R.string.intent_not_now), onClick = onSkip, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                LaButton(stringResource(R.string.intent_open_anyway), onClick = { step = Step.DURATION }, primary = false, modifier = Modifier.fillMaxWidth())
            }

            Step.DURATION -> {
                Title(stringResource(R.string.intent_duration_title))
                Spacer(Modifier.height(6.dp))
                Subtitle(stringResource(R.string.intent_duration_desc))
                Spacer(Modifier.height(22.dp))
                ChoiceRow(DURATIONS.map { it to stringResource(R.string.dur_m, it) }, minutes) { minutes = it }
                Spacer(Modifier.height(26.dp))
                LaButton(
                    stringResource(R.string.intent_open_for, label, stringResource(R.string.dur_m, minutes)),
                    onClick = { onOpen(reason, minutes) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                LaButton(stringResource(R.string.intent_cancel), onClick = onSkip, primary = false, modifier = Modifier.fillMaxWidth())
            }

            Step.TIME_UP -> {
                var wait by remember { mutableIntStateOf(5) }
                LaunchedEffect(Unit) {
                    while (wait > 0) {
                        delay(1_000)
                        wait--
                    }
                }
                Title(stringResource(R.string.intent_timeup_title, stringResource(R.string.dur_m, previous?.minutes ?: 0)))
                Spacer(Modifier.height(6.dp))
                Subtitle(stringResource(R.string.overlay_on_app, label))
                previous?.let { p ->
                    Spacer(Modifier.height(14.dp))
                    Subtitle(stringResource(R.string.intent_timeup_goal, stringResource(reasonLabel(p.reason))))
                }
                RemindersBlock(reminders, showPlan = true)
                Spacer(Modifier.height(24.dp))
                LaButton(stringResource(R.string.intent_done_leave), onClick = onSkip, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                LaButton(
                    if (wait > 0) stringResource(R.string.intent_extend_wait, wait) else stringResource(R.string.intent_extend),
                    onClick = { if (wait == 0) onOpen(IntentionReason.TIME_UP, 5) },
                    primary = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    }
}

private fun reasonLabel(r: IntentionReason): Int = when (r) {
    IntentionReason.SEARCH -> R.string.intent_reason_search
    IntentionReason.MESSAGE -> R.string.intent_reason_message
    IntentionReason.BREAK -> R.string.intent_reason_break
    IntentionReason.BORED -> R.string.intent_reason_bored
    IntentionReason.TIME_UP -> R.string.intent_reason_extra
}

fun feelingLabel(f: Feeling): Int = when (f) {
    Feeling.BORED -> R.string.feeling_bored
    Feeling.TIRED -> R.string.feeling_tired
    Feeling.STRESSED -> R.string.feeling_stressed
    Feeling.LONELY -> R.string.feeling_lonely
    Feeling.AVOIDING -> R.string.feeling_avoiding
    Feeling.HABIT -> R.string.feeling_habit
    Feeling.OTHER -> R.string.feeling_other
}

/** Pilihan perasaan, dua kolom. */
@Composable
fun FeelingGrid(onPick: (Feeling) -> Unit) {
    Feeling.entries.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { f ->
                LaButton(stringResource(feelingLabel(f)), onClick = { onPick(f) }, primary = false, modifier = Modifier.weight(1f))
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, color = La.colors.textPrimary, textAlign = TextAlign.Center)
}

@Composable
private fun Subtitle(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary, textAlign = TextAlign.Center)
}

/** Lingkaran yang membesar dan mengecil pelan, untuk mengikuti napas. */
@Composable
private fun BreathingCircle(secondsLeft: Int) {
    val t = rememberInfiniteTransition(label = "breath")
    val s by t.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4_000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathScale",
    )
    Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(170.dp)
                .scale(s)
                .clip(CircleShape)
                .background(La.colors.surface)
                .border(1.dp, La.colors.border, CircleShape),
        )
        Text(secondsLeft.toString(), style = MaterialTheme.typography.displaySmall, color = La.colors.textPrimary)
    }
}

@Composable
private fun RemindersBlock(r: Reminders, showPlan: Boolean) {
    if (r.message != null) {
        Spacer(Modifier.height(22.dp))
        LaCard {
            Text(stringResource(R.string.self_msg_from_you), style = MaterialTheme.typography.labelMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(8.dp))
            Text("“${r.message}”", style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
        }
    }
    if (showPlan && r.plan.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        LaCard {
            Text(stringResource(R.string.plan_today_title), style = MaterialTheme.typography.labelMedium, color = La.colors.textSecondary)
            r.plan.forEach { (text, done) ->
                Spacer(Modifier.height(8.dp))
                Text(
                    (if (done) "✓  " else "○  ") + text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (done) La.colors.textSecondary else La.colors.textPrimary,
                )
            }
        }
    }
}
