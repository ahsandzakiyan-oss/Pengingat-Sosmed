package id.asjelita.lessaddiction.ui.screens.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.blocking.ScheduleSpec
import id.asjelita.lessaddiction.engine.analytics.Durations
import id.asjelita.lessaddiction.ui.common.TimeFormat
import id.asjelita.lessaddiction.ui.components.ActiveSessionCard
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.FeatureRow
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.LaSwitch
import id.asjelita.lessaddiction.ui.components.ScreenHeader
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.StatusPill
import id.asjelita.lessaddiction.ui.components.rememberNow
import id.asjelita.lessaddiction.ui.screens.quick.CustomDurationDialog
import id.asjelita.lessaddiction.ui.theme.La

@Composable
fun ScheduleScreen(
    onEdit: (Long) -> Unit,
    onStrictFocus: () -> Unit,
    vm: ScheduleViewModel = viewModel(factory = ScheduleViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val locked = state.block.strictLocked
    var pauseFor by remember { mutableStateOf<ScheduleSpec?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        ScreenHeader(stringResource(R.string.schedule_title), stringResource(R.string.schedule_subtitle))

        if (locked) {
            val until = state.block.activeSession?.plannedEndAt ?: 0L
            LaCard { Text(stringResource(R.string.locked_banner, TimeFormat.clock(until, locale)), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary) }
            Spacer(Modifier.height(12.dp))
        }

        if (!state.loading && state.schedules.isEmpty()) {
            EmptyState(
                icon = R.drawable.ic_schedule,
                title = stringResource(R.string.schedule_empty_title),
                description = stringResource(R.string.schedule_empty_desc),
            ) {
                LaButton(stringResource(R.string.btn_new_schedule), onClick = { onEdit(0) }, icon = R.drawable.ic_plus)
            }
        } else {
            state.schedules.forEach { s ->
                val running = state.block.running.firstOrNull { it.spec.id == s.id }
                ScheduleCard(
                    s = s,
                    runningPausedUntil = running?.pausedUntil,
                    isRunning = running != null,
                    locked = locked,
                    onClick = { if (!locked) onEdit(s.id) },
                    onToggle = { vm.setEnabled(s.id, it) },
                    onPause = { pauseFor = s },
                    onResume = { vm.resume(s.id) },
                )
                Spacer(Modifier.height(12.dp))
            }
            LaButton(
                stringResource(R.string.btn_new_schedule),
                onClick = { onEdit(0) },
                primary = false,
                icon = R.drawable.ic_plus,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Mode Ketat
        SectionLabel(stringResource(R.string.strict_title))
        val session = state.block.activeSession
        if (session != null) {
            ActiveSessionCard(session, onEnd = { vm.endSession(session.id) })
        } else {
            LaCard(padding = 8.dp) {
                Column(Modifier.padding(horizontal = 10.dp)) {
                    FeatureRow(
                        icon = R.drawable.ic_lock,
                        title = stringResource(R.string.strict_title),
                        description = stringResource(R.string.strict_desc),
                    )
                    LaButton(
                        stringResource(R.string.strict_start),
                        onClick = onStrictFocus,
                        icon = R.drawable.ic_focus,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    )
                }
            }
        }

        // Riwayat jeda
        SectionLabel(stringResource(R.string.pause_history))
        LaCard {
            if (state.pauses.isEmpty()) {
                Text(stringResource(R.string.pause_history_empty), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            }
            val res = LocalContext.current.resources
            state.pauses.forEachIndexed { i, p ->
                if (i > 0) {
                    Spacer(Modifier.height(10.dp))
                    Divider()
                    Spacer(Modifier.height(10.dp))
                }
                Text(p.scheduleName, style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
                val end = p.endedAt ?: p.plannedEndAt
                val early = p.endedAt != null && p.endedAt < p.plannedEndAt
                Text(
                    TimeFormat.dateTime(p.startedAt, locale) + " · " + Durations.format(res, (end - p.startedAt).coerceAtLeast(60_000)) +
                        (if (early) " · " + stringResource(R.string.pause_resumed_early) else ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = La.colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    pauseFor?.let { s ->
        PauseDialog(
            name = s.name,
            onPick = { min ->
                vm.pause(s, min)
                pauseFor = null
            },
            onDismiss = { pauseFor = null },
        )
    }
}

@Composable
private fun ScheduleCard(
    s: ScheduleSpec,
    runningPausedUntil: Long?,
    isRunning: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
) {
    val ctx = LocalContext.current
    val res = ctx.resources
    val locale = LocalConfiguration.current.locales[0]
    val now = rememberNow()

    LaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    TimeFormat.window(s.startMinute, s.endMinute, res, locale) + " · " + TimeFormat.days(s.days, res, locale) +
                        " · " + (if (s.allowlistId != null) stringResource(R.string.mode_all_except) else stringResource(R.string.schedule_apps_count, s.apps.size)) +
                        (if (s.sites.isNotEmpty()) " · " + s.sites.size + " " + stringResource(R.string.tab_websites).lowercase() else ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = La.colors.textSecondary,
                )
            }
            Spacer(Modifier.width(10.dp))
            LaSwitch(s.enabled) { if (!locked) onToggle(it) }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val (label, active) = when {
                !s.enabled -> stringResource(R.string.schedule_off) to false
                runningPausedUntil != null -> stringResource(R.string.schedule_paused, Durations.format(res, (runningPausedUntil - now).coerceAtLeast(60_000))) to false
                isRunning -> stringResource(R.string.schedule_running) to true
                else -> stringResource(R.string.schedule_idle) to false
            }
            StatusPill(label, active)
            Spacer(Modifier.weight(1f))
            when {
                !isRunning || !s.enabled -> Unit
                runningPausedUntil != null -> TextButton(onClick = onResume) {
                    Text(stringResource(R.string.btn_resume), color = La.colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                }
                !locked -> TextButton(onClick = onPause) {
                    Text(stringResource(R.string.btn_pause), color = La.colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                }
                else -> Text(stringResource(R.string.locked_short), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            }
        }
    }
}

@Composable
private fun PauseDialog(name: String, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val res = LocalContext.current.resources
    var custom by remember { mutableStateOf(false) }
    if (custom) {
        CustomDurationDialog(initial = 10, max = 120, onConfirm = onPick, onDismiss = onDismiss)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = La.colors.card,
        titleContentColor = La.colors.textPrimary,
        title = { Text(stringResource(R.string.pause_dialog_title, name), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(5, 15, 30).forEach { m ->
                    LaButton(Durations.formatMinutes(res, m), onClick = { onPick(m) }, primary = false, modifier = Modifier.fillMaxWidth())
                }
                LaButton(stringResource(R.string.duration_custom), onClick = { custom = true }, primary = false, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = La.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}
