package id.asjelita.lessaddiction.ui.screens.quick

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.data.db.SessionKind
import id.asjelita.lessaddiction.engine.analytics.Durations
import id.asjelita.lessaddiction.ui.components.AppCheckRow
import id.asjelita.lessaddiction.ui.components.BlockModeCard
import id.asjelita.lessaddiction.ui.components.SiteChecklist
import id.asjelita.lessaddiction.ui.components.ChipScroller
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.LaSwitch
import id.asjelita.lessaddiction.ui.components.SearchField
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.TopBar
import id.asjelita.lessaddiction.ui.theme.La

private val PRESETS = listOf(15, 30, 60, 120)
private const val CUSTOM = -1

@Composable
fun QuickBlockScreen(kind: String, onClose: () -> Unit) {
    val vm: QuickBlockViewModel = viewModel(key = "quick-$kind", factory = QuickBlockViewModel.factory(kind))
    val state by vm.state.collectAsStateWithLifecycle()
    val res = LocalContext.current.resources
    val f = state.form
    var customOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(if (kind == SessionKind.FOCUS) R.string.focus_title else R.string.quick_title), onClose)

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
            item {
                LaCard {
                    Text(stringResource(R.string.duration_label), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    val options = PRESETS.map { it to Durations.formatMinutes(res, it) } +
                        (CUSTOM to (if (f.minutes in PRESETS) stringResource(R.string.duration_custom) else Durations.formatMinutes(res, f.minutes)))
                    ChipScroller(options, if (f.minutes in PRESETS) f.minutes else CUSTOM) { v ->
                        if (v == CUSTOM) {
                            customOpen = true
                        } else {
                            vm.setMinutes(v)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.strict_title), style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(stringResource(R.string.strict_toggle_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                        }
                        Spacer(Modifier.width(12.dp))
                        LaSwitch(f.strict, vm::setStrict)
                    }
                }
                Spacer(Modifier.height(12.dp))
                BlockModeCard(
                    allowOnly = f.allowOnly,
                    onMode = vm::setAllowOnly,
                    allowlists = state.allowlists,
                    allowlistId = f.allowlistId,
                    onAllowlist = vm::setAllowlist,
                )
                SectionLabel(stringResource(R.string.sites_to_block) + " (${f.sites.size})")
                SiteChecklist(state.websites, f.sites, state.siteFilterOn, vm::toggleSite)
                if (!f.allowOnly) {
                    SectionLabel(stringResource(R.string.apps_to_block) + " (${f.selected.size})")
                    SearchField(f.query, vm::setQuery, stringResource(R.string.picker_search))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.quick_tip),
                        style = MaterialTheme.typography.bodyMedium,
                        color = La.colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }
            // Mode "semua kecuali daftar": aplikasi tidak perlu dipilih satu per satu.
            if (!f.allowOnly && state.loading) {
                item {
                    Text(stringResource(R.string.picker_loading), color = La.colors.textSecondary, modifier = Modifier.padding(16.dp))
                }
            }
            if (!f.allowOnly) {
                items(state.apps, key = { it.packageName }) { app ->
                    AppCheckRow(app.packageName, app.label, checked = app.packageName in f.selected) { vm.toggle(app.packageName) }
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .background(La.colors.background)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            val hint = when {
                state.sessionRunning -> stringResource(R.string.session_already)
                f.allowOnly && f.allowlistId == null -> stringResource(R.string.mode_need_list)
                !f.valid -> stringResource(R.string.select_at_least_one)
                else -> null
            }
            Column {
                if (hint != null) {
                    Text(hint, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                    Spacer(Modifier.height(8.dp))
                }
                LaButton(
                    stringResource(R.string.btn_start_block, Durations.formatMinutes(res, f.minutes)),
                    onClick = { if (hint == null) vm.start(onClose) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (customOpen) {
        CustomDurationDialog(
            initial = f.minutes,
            onConfirm = {
                vm.setMinutes(it)
                customOpen = false
            },
            onDismiss = { customOpen = false },
        )
    }
}

@Composable
fun CustomDurationDialog(initial: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit, min: Int = 5, max: Int = 480) {
    val res = LocalContext.current.resources
    var value by remember { mutableFloatStateOf(initial.coerceIn(min, max).toFloat()) }
    val minutes = (value / 5).toInt() * 5
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = La.colors.card,
        titleContentColor = La.colors.textPrimary,
        title = { Text(stringResource(R.string.custom_duration_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text(Durations.formatMinutes(res, minutes.coerceAtLeast(min)), style = MaterialTheme.typography.headlineMedium, color = La.colors.textPrimary)
                Spacer(Modifier.height(12.dp))
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = min.toFloat()..max.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = La.colors.accent,
                        activeTrackColor = La.colors.accent,
                        inactiveTrackColor = La.colors.track,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(minutes.coerceAtLeast(min)) }) {
                Text(stringResource(R.string.btn_ok), color = La.colors.textPrimary, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = La.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}
