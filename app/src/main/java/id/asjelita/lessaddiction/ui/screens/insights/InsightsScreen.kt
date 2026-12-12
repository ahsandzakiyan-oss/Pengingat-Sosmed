package id.asjelita.lessaddiction.ui.screens.insights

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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.model.AppUsage
import id.asjelita.lessaddiction.engine.Permissions
import id.asjelita.lessaddiction.engine.analytics.Durations
import id.asjelita.lessaddiction.ui.common.TimeFormat
import id.asjelita.lessaddiction.ui.components.BarChart
import id.asjelita.lessaddiction.ui.components.ChoiceRow
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.ScreenHeader
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.StatTile
import id.asjelita.lessaddiction.ui.components.ThinProgress
import id.asjelita.lessaddiction.ui.theme.La
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

@Composable
fun InsightsScreen(vm: InsightsViewModel = viewModel(factory = InsightsViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val res = ctx.resources
    val locale = LocalConfiguration.current.locales[0]
    val fmt = { ms: Long -> Durations.format(res, ms) }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        ScreenHeader(stringResource(R.string.insights_title), stringResource(R.string.insights_subtitle))

        ChoiceRow(
            options = listOf(
                Range.DAY to stringResource(R.string.range_day),
                Range.WEEK to stringResource(R.string.range_week),
                Range.MONTH to stringResource(R.string.range_month),
            ),
            selected = state.range,
            onSelect = vm::setRange,
        )

        // ---------- Pemakaian perangkat (dari Android) ----------
        SectionLabel(stringResource(R.string.insights_device_title))
        if (!state.loading && !state.hasUsageAccess) {
            EmptyState(
                icon = R.drawable.ic_insights,
                title = stringResource(R.string.need_usage_title),
                description = stringResource(R.string.need_usage_desc),
            ) {
                LaButton(stringResource(R.string.btn_grant), onClick = { Permissions.openUsageAccess(ctx) })
            }
        } else if (state.range == Range.DAY) {
            val snap = state.today
            Row {
                StatTile(stringResource(R.string.stat_screen_time), fmt(snap.screenTimeMs), Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                StatTile(stringResource(R.string.stat_social_today), fmt(snap.socialMs), Modifier.weight(1f))
            }
            SectionLabel(stringResource(R.string.insights_social_breakdown))
            UsageList(snap.apps.filter { it.isSocial }, fmt)
            SectionLabel(stringResource(R.string.insights_top_apps))
            UsageList(snap.apps.take(8), fmt)
        } else {
            LaCard {
                ChoiceRow(
                    options = listOf(
                        Metric.SCREEN to stringResource(R.string.metric_screen),
                        Metric.SOCIAL to stringResource(R.string.metric_social),
                    ),
                    selected = state.metric,
                    onSelect = vm::setMetric,
                )
                Spacer(Modifier.height(16.dp))
                var selected by remember(state.range) { mutableIntStateOf(state.bars.lastIndex.coerceAtLeast(0)) }
                if (selected > state.bars.lastIndex) selected = state.bars.lastIndex.coerceAtLeast(0)
                val sel = state.bars.getOrNull(selected)
                if (sel != null) {
                    val date = Instant.ofEpochMilli(sel.day).atZone(ZoneId.systemDefault()).toLocalDate()
                    Text(
                        date.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = La.colors.textSecondary,
                    )
                    Text(
                        sel.ms?.let(fmt) ?: stringResource(R.string.insights_no_data_day),
                        style = MaterialTheme.typography.headlineMedium,
                        color = La.colors.textPrimary,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                val maxMs = state.bars.mapNotNull { it.ms }.maxOrNull() ?: 0L
                val labels = state.bars.mapIndexed { i, b ->
                    val d = Instant.ofEpochMilli(b.day).atZone(ZoneId.systemDefault()).toLocalDate()
                    if (state.range == Range.WEEK) {
                        d.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
                    } else if (i % 5 == 4 || i == state.bars.lastIndex) {
                        d.dayOfMonth.toString()
                    } else {
                        ""
                    }
                }
                val metricName = stringResource(if (state.metric == Metric.SCREEN) R.string.metric_screen else R.string.metric_social)
                BarChart(
                    values = state.bars.map { it.ms },
                    selected = selected,
                    onSelect = { selected = it },
                    labels = labels,
                    maxLabel = fmt(maxMs),
                    description = stringResource(R.string.chart_desc, metricName, fmt(state.totalMs), fmt(state.avgMs)),
                )
                Spacer(Modifier.height(16.dp))
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.insights_total), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                        Text(fmt(state.totalMs), style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.insights_avg), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                        Text(fmt(state.avgMs), style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
                    }
                }
                // Tampilan tabel untuk aksesibilitas / pembacaan angka pasti
                var showList by remember { mutableStateOf(false) }
                TextButton(onClick = { showList = !showList }) {
                    Text(
                        stringResource(if (showList) R.string.insights_hide_list else R.string.insights_show_list),
                        color = La.colors.textPrimary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (showList) {
                    state.bars.asReversed().forEach { b ->
                        val d = Instant.ofEpochMilli(b.day).atZone(ZoneId.systemDefault()).toLocalDate()
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text(
                                d.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = La.colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                b.ms?.let(fmt) ?: stringResource(R.string.insights_no_data_day),
                                style = MaterialTheme.typography.bodyMedium,
                                color = La.colors.textPrimary,
                            )
                        }
                    }
                }
            }
            SectionLabel(stringResource(R.string.insights_top_range))
            UsageList(state.topApps, fmt)
            state.historySince?.let { since ->
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.insights_history_since, TimeFormat.date(since, locale)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = La.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        // ---------- Dicatat LessAddiction ----------
        SectionLabel(stringResource(R.string.insights_app_title))
        Row {
            StatTile(stringResource(R.string.insights_focus_time), fmt(state.focusMs), Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            StatTile(
                stringResource(R.string.insights_sessions),
                stringResource(R.string.insights_sessions_of, state.sessionsCompleted, state.sessionsTotal),
                Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        LaCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.insights_blocks), style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary, modifier = Modifier.weight(1f))
                Text(state.blockCount.toString(), style = MaterialTheme.typography.headlineSmall, color = La.colors.textPrimary)
            }
            if (state.blockCount == 0) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.insights_no_blocks), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            } else {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.insights_top_blocked), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                state.topBlocked.forEach { (label, count) ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = La.colors.textPrimary, modifier = Modifier.weight(1f))
                        Text("$count×", style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.insights_recent_blocks), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                state.recentBlocks.forEach { b ->
                    val reason = when (b.source) {
                        "QUICK" -> R.string.blocked_reason_quick
                        "FOCUS" -> R.string.blocked_reason_focus
                        "SCHEDULE" -> R.string.blocked_reason_schedule
                        "SHORTS" -> R.string.shorts_title
                        else -> R.string.blocked_reason_manual
                    }
                    Column(Modifier.padding(vertical = 5.dp)) {
                        Text(b.label, style = MaterialTheme.typography.bodyLarge, color = La.colors.textPrimary)
                        Text(
                            TimeFormat.dateTime(b.time, locale) + " · " + stringResource(reason),
                            style = MaterialTheme.typography.bodyMedium,
                            color = La.colors.textSecondary,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.insights_source_note),
            style = MaterialTheme.typography.bodyMedium,
            color = La.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun UsageList(apps: List<AppUsage>, fmt: (Long) -> String) {
    LaCard {
        if (apps.isEmpty()) {
            Text(stringResource(R.string.insights_no_data), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            return@LaCard
        }
        val max = apps.maxOf { it.durationMs }.coerceAtLeast(1L)
        apps.forEachIndexed { i, app ->
            if (i > 0) {
                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(12.dp))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = La.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text(fmt(app.durationMs), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            }
            Spacer(Modifier.height(8.dp))
            ThinProgress(app.durationMs.toFloat() / max)
        }
    }
}
