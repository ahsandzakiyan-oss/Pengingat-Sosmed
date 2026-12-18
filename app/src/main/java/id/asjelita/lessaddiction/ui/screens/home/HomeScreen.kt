package id.asjelita.lessaddiction.ui.screens.home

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.data.db.SessionKind
import id.asjelita.lessaddiction.engine.Permissions
import id.asjelita.lessaddiction.engine.analytics.Durations
import id.asjelita.lessaddiction.ui.common.TimeFormat
import id.asjelita.lessaddiction.ui.components.ActiveSessionCard
import id.asjelita.lessaddiction.ui.components.CheckCircle
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.FeatureRow
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.StatTile
import id.asjelita.lessaddiction.ui.components.StatusPill
import id.asjelita.lessaddiction.ui.components.ThinProgress
import id.asjelita.lessaddiction.ui.navigation.Dest
import id.asjelita.lessaddiction.ui.theme.La
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    onOpen: (Dest) -> Unit,
    onQuick: (String) -> Unit,
    onTasks: () -> Unit,
    vm: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val res = ctx.resources
    val locale = LocalConfiguration.current.locales[0]
    val block = state.block

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    val hour = LocalTime.now().hour
    val greeting = stringResource(
        when (hour) {
            in 4..10 -> R.string.greeting_morning
            in 11..14 -> R.string.greeting_afternoon
            in 15..17 -> R.string.greeting_evening
            else -> R.string.greeting_night
        },
    )
    val date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale))

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Column(Modifier.padding(top = 24.dp, bottom = 20.dp)) {
            Text(date, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(4.dp))
            Text(greeting, style = MaterialTheme.typography.displaySmall, color = La.colors.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
        }

        // Sesi yang sedang berjalan (hitung mundur)
        val session = block.activeSession
        if (session != null) {
            ActiveSessionCard(session, onEnd = { vm.endSession(session.id) })
            Spacer(Modifier.height(14.dp))
        }

        // Status blokir dari mesin blokir (data asli)
        val anyBlocking = block.anyBlocking
        val active = anyBlocking && state.accessibilityOn
        val runningSchedule = block.running.firstOrNull { !it.paused }
        val (pill, desc) = when {
            anyBlocking && !state.accessibilityOn ->
                stringResource(R.string.status_needs_a11y) to stringResource(R.string.status_needs_a11y_desc)
            session != null -> stringResource(R.string.status_active) to stringResource(
                R.string.status_session_desc,
                stringResource(if (session.kind == SessionKind.FOCUS) R.string.focus_title else R.string.quick_title),
                TimeFormat.clock(session.plannedEndAt, locale),
            )
            runningSchedule != null ->
                stringResource(R.string.status_active) to stringResource(R.string.status_schedule_desc, runningSchedule.spec.name)
            block.manualOn && state.blocklistCount == 0 ->
                stringResource(R.string.status_inactive) to stringResource(R.string.status_no_apps_desc)
            block.manualOn -> stringResource(R.string.status_active) to stringResource(R.string.status_active_desc, state.blocklistCount)
            else -> stringResource(R.string.status_inactive) to stringResource(R.string.status_inactive_desc)
        }
        LaCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.status_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = La.colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(pill, active = active)
            }
            Spacer(Modifier.height(8.dp))
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(16.dp))
            if (session == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LaButton(
                        stringResource(R.string.btn_quick_block),
                        onClick = { onQuick(SessionKind.QUICK) },
                        icon = R.drawable.ic_bolt,
                        modifier = Modifier.weight(1f),
                    )
                    LaButton(
                        stringResource(R.string.btn_start_focus),
                        onClick = { onQuick(SessionKind.FOCUS) },
                        primary = false,
                        icon = R.drawable.ic_focus,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            LaButton(
                stringResource(R.string.btn_manage_block),
                onClick = { onOpen(Dest.BLOCK) },
                primary = false,
                icon = R.drawable.ic_block,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Pengingat tugas
        SectionLabel(stringResource(R.string.tasks_title))
        LaCard(onClick = onTasks) {
            if (state.openTasks.isEmpty()) {
                Text(stringResource(R.string.tasks_home_empty), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            } else {
                Text(
                    stringResource(R.string.tasks_still, state.openTasks.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = La.colors.textPrimary,
                )
                state.openTasks.take(3).forEach { t ->
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CheckCircle(false)
                        Spacer(Modifier.width(10.dp))
                        Text(id.asjelita.lessaddiction.data.tasks.TaskRepository.label(t), style = MaterialTheme.typography.bodyLarge, color = La.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val more = state.openTasks.size - 3
                if (more > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.tasks_more, more), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                }
            }
        }

        if (!state.loading && !state.hasUsageAccess) {
            Spacer(Modifier.height(14.dp))
            LaCard {
                Text(stringResource(R.string.need_usage_title), style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.need_usage_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.need_usage_restricted), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                Spacer(Modifier.height(14.dp))
                LaButton(stringResource(R.string.btn_grant), onClick = { Permissions.openUsageAccess(ctx) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                LaButton(
                    stringResource(R.string.btn_app_info),
                    onClick = { ctx.startActivity(Permissions.appInfoIntent(ctx)) },
                    primary = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        SectionLabel(stringResource(R.string.insights_title))
        val dash = "—"
        val usageReady = state.hasUsageAccess && !state.loading
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(stringResource(R.string.stat_screen_time), if (usageReady) Durations.format(res, state.screenTimeMs) else dash, Modifier.weight(1f))
            StatTile(stringResource(R.string.stat_social_today), if (usageReady) Durations.format(res, state.socialMs) else dash, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(stringResource(R.string.stat_focus_today), Durations.format(res, state.focusTodayMs), Modifier.weight(1f))
            StatTile(stringResource(R.string.stat_blocked_apps), state.blocklistCount.toString(), Modifier.weight(1f))
        }

        // Progres terhadap batas harian sosmed
        if (usageReady) {
            SectionLabel(stringResource(R.string.progress_title))
            val limitMs = state.dailyLimitMin * 60_000L
            LaCard {
                Text(
                    stringResource(R.string.progress_social_limit, Durations.format(res, state.socialMs), Durations.format(res, limitMs)),
                    style = MaterialTheme.typography.titleSmall,
                    color = La.colors.textPrimary,
                )
                Spacer(Modifier.height(12.dp))
                ThinProgress(if (limitMs > 0) state.socialMs.toFloat() / limitMs else 0f)
                Spacer(Modifier.height(10.dp))
                val over = state.socialMs - limitMs
                Text(
                    if (over > 0) {
                        stringResource(R.string.progress_over, Durations.format(res, over))
                    } else {
                        stringResource(R.string.progress_left, Durations.format(res, -over))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = La.colors.textSecondary,
                )
            }
        }

        SectionLabel(stringResource(R.string.reminder_title))
        LaCard(onClick = { onOpen(Dest.SETTINGS) }, padding = 8.dp) {
            Row(Modifier.padding(horizontal = 10.dp)) {
                FeatureRow(
                    icon = R.drawable.ic_bell,
                    title = stringResource(R.string.reminder_title),
                    description = if (state.reminderEnabled) {
                        stringResource(R.string.reminder_on, Durations.formatMinutes(res, state.intervalMin))
                    } else {
                        stringResource(R.string.reminder_off)
                    },
                ) {
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = La.colors.textSecondary)
                }
            }
        }

        SectionLabel(stringResource(R.string.schedules_active_title))
        if (block.running.isEmpty()) {
            EmptyState(
                icon = R.drawable.ic_schedule,
                title = stringResource(R.string.schedules_none),
                description = stringResource(R.string.schedule_empty_desc),
            ) {
                LaButton(stringResource(R.string.nav_schedule), onClick = { onOpen(Dest.SCHEDULE) }, primary = false)
            }
        } else {
            LaCard(onClick = { onOpen(Dest.SCHEDULE) }) {
                block.running.forEachIndexed { i, r ->
                    if (i > 0) {
                        Spacer(Modifier.height(10.dp))
                        Divider()
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.spec.name, style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
                            Text(
                                TimeFormat.window(r.spec.startMinute, r.spec.endMinute, res, locale),
                                style = MaterialTheme.typography.bodyMedium,
                                color = La.colors.textSecondary,
                            )
                        }
                        val until = r.pausedUntil
                        StatusPill(
                            if (until != null) {
                                stringResource(R.string.schedule_paused, Durations.format(res, (until - block.now).coerceAtLeast(60_000)))
                            } else {
                                stringResource(R.string.schedule_running)
                            },
                            active = until == null,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}
