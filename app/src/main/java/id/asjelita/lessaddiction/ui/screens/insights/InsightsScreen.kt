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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.FeatureRow
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.PhaseBadge
import id.asjelita.lessaddiction.ui.components.ScreenHeader
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.StatTile
import id.asjelita.lessaddiction.ui.components.ThinProgress
import id.asjelita.lessaddiction.ui.theme.La

@Composable
fun InsightsScreen(vm: InsightsViewModel = viewModel(factory = InsightsViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val res = ctx.resources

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

        if (!state.loading && !state.hasUsageAccess) {
            EmptyState(
                icon = R.drawable.ic_insights,
                title = stringResource(R.string.need_usage_title),
                description = stringResource(R.string.need_usage_desc),
            ) {
                LaButton(stringResource(R.string.btn_grant), onClick = { Permissions.openUsageAccess(ctx) })
            }
        } else {
            val snap = state.snapshot
            Row {
                StatTile(stringResource(R.string.stat_screen_time), Durations.format(res, snap.screenTimeMs), Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                StatTile(stringResource(R.string.stat_social_today), Durations.format(res, snap.socialMs), Modifier.weight(1f))
            }

            SectionLabel(stringResource(R.string.insights_social_breakdown))
            UsageList(snap.apps.filter { it.isSocial }, res)

            SectionLabel(stringResource(R.string.insights_top_apps))
            UsageList(snap.apps.take(8), res)
        }

        SectionLabel(stringResource(R.string.insights_more_title))
        LaCard(padding = 8.dp) {
            Column(Modifier.padding(horizontal = 10.dp)) {
                FeatureRow(
                    icon = R.drawable.ic_insights,
                    title = stringResource(R.string.insights_more_title),
                    description = stringResource(R.string.insights_more_desc),
                ) { PhaseBadge(5) }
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
private fun UsageList(apps: List<AppUsage>, res: android.content.res.Resources) {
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
                Text(Durations.format(res, app.durationMs), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            }
            Spacer(Modifier.height(8.dp))
            ThinProgress(app.durationMs.toFloat() / max)
        }
    }
}
