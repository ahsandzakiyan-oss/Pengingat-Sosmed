package id.asjelita.lessaddiction.ui.screens.discipline

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.data.db.PlanItemEntity
import id.asjelita.lessaddiction.data.discipline.DisciplineRepository
import id.asjelita.lessaddiction.domain.discipline.Feeling
import id.asjelita.lessaddiction.domain.discipline.TimeOfDay
import id.asjelita.lessaddiction.engine.blocking.BlockAccessibilityService
import id.asjelita.lessaddiction.engine.discipline.feelingLabel
import id.asjelita.lessaddiction.ui.components.AccessibilityDisclosureDialog
import id.asjelita.lessaddiction.ui.components.CheckCircle
import id.asjelita.lessaddiction.ui.components.ChoiceRow
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.LaSwitch
import id.asjelita.lessaddiction.ui.components.ScreenHeader
import id.asjelita.lessaddiction.ui.components.SearchField
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.ThinProgress
import id.asjelita.lessaddiction.ui.theme.La
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private val PAUSES = listOf(5, 10, 20)
private val REMINDER_TIMES = listOf(20 * 60, 21 * 60, 22 * 60)

/** Yang sedang diubah lewat dialog teks. */
private sealed interface Editing {
    data class Habit(val id: Long, val text: String) : Editing
    data class Plan(val id: Long, val text: String) : Editing
    data class Message(val id: Long, val text: String) : Editing
}

/** Tab Disiplin: rencana, rutinitas, refleksi, tanya niat, jurnal dorongan, dan pesan untuk diri sendiri. */
@Composable
fun DisciplineScreen(vm: DisciplineViewModel = viewModel(factory = DisciplineViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val s = state.settings

    var editing by remember { mutableStateOf<Editing?>(null) }
    var confirmDeleteHabit by remember { mutableStateOf<Long?>(null) }
    var showUrgeDialog by remember { mutableStateOf(false) }
    var showDisclosure by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        ScreenHeader(stringResource(R.string.discipline_title), stringResource(R.string.discipline_subtitle))

        // ---------- Rencana hari ini ----------
        SectionLabel(stringResource(R.string.plan_today_title))
        LaCard {
            if (state.planToday.isEmpty()) {
                Hint(stringResource(R.string.plan_today_empty))
                Spacer(Modifier.height(12.dp))
            }
            state.planToday.forEach { p ->
                PlanRow(p, onToggle = { vm.setPlanDone(p.id, !p.done) }, onEdit = { editing = Editing.Plan(p.id, p.text) }, onDelete = { vm.deletePlan(p.id) })
            }
            if (state.planToday.size < DisciplineRepository.MAX_PLANS) {
                if (state.planToday.isNotEmpty()) Spacer(Modifier.height(8.dp))
                AddRow(stringResource(R.string.plan_add_hint), DisciplineRepository.MAX_PLAN_LEN) { vm.addPlan(false, it) }
            }
        }

        // ---------- Rutinitas ----------
        val doneHabits = state.habits.count { it.doneToday }
        SectionLabel(
            if (state.habits.isEmpty()) stringResource(R.string.routine_title)
            else stringResource(R.string.routine_title) + " · " + stringResource(R.string.routine_progress, doneHabits, state.habits.size),
        )
        LaCard {
            if (state.habits.isEmpty()) {
                Hint(stringResource(R.string.routine_empty))
                Spacer(Modifier.height(12.dp))
            }
            state.habits.forEach { h ->
                HabitRowView(
                    h,
                    onToggle = { vm.setHabitDone(h.habit.id, !h.doneToday) },
                    onEdit = { editing = Editing.Habit(h.habit.id, h.habit.name) },
                    onDelete = { confirmDeleteHabit = h.habit.id },
                )
            }
            if (state.habits.size < DisciplineRepository.MAX_HABITS) {
                if (state.habits.isNotEmpty()) Spacer(Modifier.height(8.dp))
                AddRow(stringResource(R.string.routine_add_hint), DisciplineRepository.MAX_HABIT_LEN) { vm.addHabit(it) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Hint(stringResource(R.string.routine_widget_tip), Modifier.padding(horizontal = 4.dp))

        // ---------- Refleksi malam ----------
        SectionLabel(stringResource(R.string.reflect_title))
        LaCard {
            val saved = state.reflectionToday
            var rating by remember(saved?.savedAt) { mutableIntStateOf(saved?.rating ?: -1) }
            var note by remember(saved?.savedAt) { mutableStateOf(saved?.note.orEmpty()) }
            Text(stringResource(R.string.reflect_question), style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
            Spacer(Modifier.height(10.dp))
            ChoiceRow(
                listOf(
                    2 to stringResource(R.string.reflect_good),
                    1 to stringResource(R.string.reflect_partly),
                    0 to stringResource(R.string.reflect_not_yet),
                ),
                rating,
            ) { rating = it }
            Spacer(Modifier.height(12.dp))
            InputBox(note, { note = it.take(DisciplineRepository.MAX_NOTE_LEN) }, stringResource(R.string.reflect_note_hint), singleLine = false)
            Spacer(Modifier.height(12.dp))
            val changed = saved == null || saved.rating != rating || saved.note != note.trim()
            LaButton(
                if (saved != null && !changed) stringResource(R.string.reflect_saved) else stringResource(R.string.reflect_save),
                onClick = { if (rating >= 0) vm.saveReflection(rating, note) },
                primary = rating >= 0 && changed,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            ReflectionWeek(state.today, state.reflectionWeek.map { it?.rating })
        }

        // ---------- Rencana besok ----------
        SectionLabel(stringResource(R.string.plan_tomorrow_title))
        LaCard {
            if (state.planTomorrow.isEmpty()) {
                Hint(stringResource(R.string.plan_tomorrow_empty))
                Spacer(Modifier.height(12.dp))
            }
            state.planTomorrow.forEach { p ->
                PlanRow(p, onToggle = null, onEdit = { editing = Editing.Plan(p.id, p.text) }, onDelete = { vm.deletePlan(p.id) })
            }
            if (state.planTomorrow.size < DisciplineRepository.MAX_PLANS) {
                if (state.planTomorrow.isNotEmpty()) Spacer(Modifier.height(8.dp))
                AddRow(stringResource(R.string.plan_add_hint), DisciplineRepository.MAX_PLAN_LEN) { vm.addPlan(true, it) }
            }
            Spacer(Modifier.height(16.dp))
            Divider()
            Spacer(Modifier.height(14.dp))
            SwitchRow(
                title = stringResource(R.string.plan_reminder),
                desc = stringResource(R.string.plan_reminder_desc),
                checked = s.planReminderEnabled,
            ) { on ->
                if (on && !state.notificationsOn && Build.VERSION.SDK_INT >= 33) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                vm.setPlanReminder(on)
            }
            if (s.planReminderEnabled) {
                Spacer(Modifier.height(12.dp))
                ChoiceRow(
                    REMINDER_TIMES.map { it to String.format(java.util.Locale.ROOT, "%02d.%02d", it / 60, it % 60) },
                    if (s.planReminderMinute in REMINDER_TIMES) s.planReminderMinute else -1,
                ) { vm.setPlanReminderMinute(it) }
            }
        }

        // ---------- Tanya niat ----------
        SectionLabel(stringResource(R.string.intent_section))
        LaCard {
            SwitchRow(
                title = stringResource(R.string.intent_enable),
                desc = stringResource(R.string.intent_enable_desc),
                checked = s.intentionEnabled,
            ) { on ->
                vm.setIntention(on)
                if (on && !state.accessibilityOn) showDisclosure = true
            }
            if (s.intentionEnabled && !state.accessibilityOn) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.intent_needs_a11y),
                        style = MaterialTheme.typography.bodyMedium,
                        color = La.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    LaButton(stringResource(R.string.btn_turn_on), onClick = { showDisclosure = true }, primary = false)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.intent_pause_label), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(8.dp))
            ChoiceRow(
                PAUSES.map { it to stringResource(R.string.seconds_short, it) },
                if (s.intentionPauseSec in PAUSES) s.intentionPauseSec else -1,
            ) { vm.setIntentionPause(it) }
            val i = state.intention
            if (i.prompts > 0) {
                Spacer(Modifier.height(16.dp))
                Divider()
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.last_7_days), style = MaterialTheme.typography.labelMedium, color = La.colors.textSecondary)
                Spacer(Modifier.height(10.dp))
                Row {
                    MiniStat(stringResource(R.string.intent_stat_asked), i.prompts.toString(), Modifier.weight(1f))
                    MiniStat(stringResource(R.string.intent_stat_skipped), i.skipped.toString(), Modifier.weight(1f))
                    MiniStat(stringResource(R.string.intent_stat_bored), i.bored.toString(), Modifier.weight(1f))
                }
            }
        }

        // ---------- Jurnal dorongan ----------
        SectionLabel(stringResource(R.string.urge_title))
        LaCard {
            Hint(stringResource(R.string.urge_desc))
            Spacer(Modifier.height(14.dp))
            LaButton(stringResource(R.string.urge_log), onClick = { showUrgeDialog = true }, icon = R.drawable.ic_plus, modifier = Modifier.fillMaxWidth())
            val sum = state.urgeSummary
            if (sum.total > 0) {
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.urge_week_count, sum.total), style = MaterialTheme.typography.labelMedium, color = La.colors.textSecondary)
                val max = sum.byFeeling.firstOrNull()?.second ?: 1
                sum.byFeeling.take(4).forEach { (f, n) ->
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(feelingLabel(f)), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary, modifier = Modifier.weight(1f))
                        Text(n.toString(), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                    }
                    Spacer(Modifier.height(6.dp))
                    ThinProgress(n.toFloat() / max)
                }
                sum.topTime?.let { t ->
                    Spacer(Modifier.height(14.dp))
                    Text(
                        stringResource(R.string.urge_top_time, stringResource(timeLabel(t))),
                        style = MaterialTheme.typography.bodyMedium,
                        color = La.colors.textPrimary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Divider()
                val locale = LocalConfiguration.current.locales[0]
                val fmt = remember(locale) { DateTimeFormatter.ofPattern("EEE HH.mm", locale) }
                state.urges.take(5).forEach { u ->
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                Instant.ofEpochMilli(u.time).atZone(ZoneId.systemDefault()).format(fmt) + " · " + stringResource(feelingLabel(Feeling.parse(u.feeling))),
                                style = MaterialTheme.typography.bodyMedium,
                                color = La.colors.textPrimary,
                            )
                            if (u.note.isNotBlank()) {
                                Text(u.note, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        DeleteIcon { vm.deleteUrge(u.id) }
                    }
                }
            }
        }

        // ---------- Pesan untuk diri sendiri ----------
        SectionLabel(stringResource(R.string.self_msg_title))
        LaCard {
            Hint(stringResource(R.string.self_msg_desc))
            Spacer(Modifier.height(12.dp))
            state.messages.forEach { m ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { editing = Editing.Message(m.id, m.text) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("“${m.text}”", style = MaterialTheme.typography.bodyLarge, color = La.colors.textPrimary, modifier = Modifier.weight(1f))
                    DeleteIcon { vm.deleteMessage(m.id) }
                }
            }
            if (state.messages.size < DisciplineRepository.MAX_MESSAGES) {
                if (state.messages.isNotEmpty()) Spacer(Modifier.height(8.dp))
                AddRow(stringResource(R.string.self_msg_hint), DisciplineRepository.MAX_MESSAGE_LEN) { vm.addMessage(it) }
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    // ---------- Dialog ----------
    editing?.let { e ->
        val (title, initial, max) = when (e) {
            is Editing.Habit -> Triple(stringResource(R.string.routine_edit), e.text, DisciplineRepository.MAX_HABIT_LEN)
            is Editing.Plan -> Triple(stringResource(R.string.plan_edit), e.text, DisciplineRepository.MAX_PLAN_LEN)
            is Editing.Message -> Triple(stringResource(R.string.self_msg_edit), e.text, DisciplineRepository.MAX_MESSAGE_LEN)
        }
        TextEditDialog(title, initial, max, onDismiss = { editing = null }) { text ->
            when (e) {
                is Editing.Habit -> vm.renameHabit(e.id, text)
                is Editing.Plan -> vm.editPlan(e.id, text)
                is Editing.Message -> vm.editMessage(e.id, text)
            }
            editing = null
        }
    }
    confirmDeleteHabit?.let { id ->
        val name = state.habits.firstOrNull { it.habit.id == id }?.habit?.name.orEmpty()
        ConfirmDialog(
            title = stringResource(R.string.confirm_remove_title, name.take(40)),
            text = stringResource(R.string.routine_delete_desc),
            confirmLabel = stringResource(R.string.btn_delete),
            onConfirm = {
                vm.deleteHabit(id)
                confirmDeleteHabit = null
            },
            onDismiss = { confirmDeleteHabit = null },
        )
    }
    if (showUrgeDialog) {
        UrgeDialog(onDismiss = { showUrgeDialog = false }) { f, note ->
            vm.logUrge(f, note)
            showUrgeDialog = false
        }
    }
    if (showDisclosure) {
        AccessibilityDisclosureDialog(
            onAgree = {
                showDisclosure = false
                BlockAccessibilityService.openSettings(ctx)
            },
            onDismiss = { showDisclosure = false },
        )
    }
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary, modifier = modifier)
}

@Composable
private fun SwitchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        LaSwitch(checked, onChange)
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = La.colors.textPrimary)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
    }
}

@Composable
private fun DeleteIcon(onClick: () -> Unit) {
    Icon(
        painterResource(R.drawable.ic_close),
        contentDescription = stringResource(R.string.btn_delete),
        tint = La.colors.textSecondary,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(8.dp)
            .size(18.dp),
    )
}

@Composable
private fun PlanRow(p: PlanItemEntity, onToggle: (() -> Unit)?, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onEdit)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onToggle != null) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Checkbox, onClick = onToggle)
                    .padding(4.dp),
            ) { CheckCircle(p.done) }
        } else {
            Text("•", style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary, modifier = Modifier.padding(horizontal = 10.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            p.text,
            style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (p.done) TextDecoration.LineThrough else null),
            color = if (p.done) La.colors.textSecondary else La.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        DeleteIcon(onDelete)
    }
}

@Composable
private fun HabitRowView(h: HabitRow, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onEdit)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(CircleShape)
                .clickable(role = Role.Checkbox, onClick = onToggle)
                .padding(4.dp),
        ) { CheckCircle(h.doneToday) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                h.habit.name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (h.doneToday) La.colors.textSecondary else La.colors.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                h.week.forEach { done ->
                    Box(
                        Modifier
                            .padding(end = 4.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (done) La.colors.accent else La.colors.track),
                    )
                }
                if (h.streak >= 2) {
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.routine_streak, h.streak), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                }
            }
        }
        DeleteIcon(onDelete)
    }
}

/** Tujuh hari terakhir: penuh = berhasil, abu-abu = sebagian, garis = belum, kosong = tidak diisi. */
@Composable
private fun ReflectionWeek(today: Long, ratings: List<Int?>) {
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ratings.forEachIndexed { i, r ->
            val day = LocalDate.ofEpochDay(today - (6 - i))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            when (r) {
                                2 -> La.colors.accent
                                1 -> La.colors.textSecondary
                                else -> La.colors.card
                            },
                        )
                        .border(1.dp, if (r == null) La.colors.track else La.colors.border, CircleShape),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = La.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun timeLabel(t: TimeOfDay): Int = when (t) {
    TimeOfDay.EARLY -> R.string.tod_early
    TimeOfDay.MORNING -> R.string.tod_morning
    TimeOfDay.MIDDAY -> R.string.tod_midday
    TimeOfDay.AFTERNOON -> R.string.tod_afternoon
    TimeOfDay.EVENING -> R.string.tod_evening
}

/** Kotak teks + tombol tambah. */
@Composable
private fun AddRow(hint: String, maxLen: Int, onAdd: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    fun submit() {
        if (input.isNotBlank()) {
            onAdd(input)
            input = ""
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            InputBox(input, { input = it.take(maxLen) }, hint, singleLine = true, onDone = { submit() })
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(La.colors.accent)
                .clickable(role = Role.Button) { submit() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_plus), contentDescription = stringResource(R.string.btn_add), tint = La.colors.onAccent)
        }
    }
}

@Composable
private fun InputBox(value: String, onChange: (String) -> Unit, hint: String, singleLine: Boolean, onDone: () -> Unit = {}) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(La.colors.surface)
            .border(1.dp, La.colors.border, shape)
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = La.colors.textPrimary),
            cursorBrush = SolidColor(La.colors.textPrimary),
            keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Done else ImeAction.Default),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TextEditDialog(title: String, initial: String, maxLen: Int, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = La.colors.card,
        titleContentColor = La.colors.textPrimary,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { SearchField(text, { text = it.take(maxLen) }, title, showIcon = false) },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onSave(text) }) {
                Text(stringResource(R.string.btn_save), color = La.colors.textPrimary, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = La.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}

/** Catat dorongan: pilih perasaan, catatan opsional. */
@Composable
private fun UrgeDialog(onDismiss: () -> Unit, onSave: (Feeling, String) -> Unit) {
    var feeling by remember { mutableStateOf<Feeling?>(null) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = La.colors.card,
        titleContentColor = La.colors.textPrimary,
        title = { Text(stringResource(R.string.intent_feel_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Feeling.entries.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { f ->
                            val on = f == feeling
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (on) La.colors.accent else La.colors.surface)
                                    .border(1.dp, if (on) La.colors.accent else La.colors.border, RoundedCornerShape(14.dp))
                                    .clickable(role = Role.RadioButton) { feeling = f }
                                    .padding(vertical = 11.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    stringResource(feelingLabel(f)),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (on) La.colors.onAccent else La.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(4.dp))
                SearchField(note, { note = it.take(DisciplineRepository.MAX_NOTE_LEN) }, stringResource(R.string.urge_note_hint), showIcon = false)
            }
        },
        confirmButton = {
            TextButton(onClick = { feeling?.let { onSave(it, note) } }) {
                Text(
                    stringResource(R.string.btn_save),
                    color = if (feeling != null) La.colors.textPrimary else La.colors.textSecondary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = La.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}
