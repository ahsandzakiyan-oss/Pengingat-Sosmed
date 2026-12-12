package id.asjelita.lessaddiction.ui.screens.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.ui.common.TimeFormat
import id.asjelita.lessaddiction.ui.components.AppCheckRow
import id.asjelita.lessaddiction.ui.components.BlockModeCard
import id.asjelita.lessaddiction.ui.components.SiteChecklist
import id.asjelita.lessaddiction.ui.components.ChipScroller
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.SearchField
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.TopBar
import id.asjelita.lessaddiction.ui.theme.La

@Composable
fun ScheduleEditorScreen(id: Long, onClose: () -> Unit) {
    val vm: ScheduleEditorViewModel = viewModel(key = "schedule-$id", factory = ScheduleEditorViewModel.factory(id))
    val state by vm.state.collectAsStateWithLifecycle()
    val f = state.form
    val ctx = LocalContext.current
    val res = ctx.resources
    val locale = LocalConfiguration.current.locales[0]
    var picking by remember { mutableStateOf<String?>(null) } // "start" / "end"
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(if (state.isNew) R.string.btn_new_schedule else R.string.schedule_edit), onClose) {
            if (!state.isNew && !state.locked) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text(stringResource(R.string.btn_delete), color = La.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
            item {
                if (state.locked) {
                    LaCard { Text(stringResource(R.string.locked_short), color = La.colors.textPrimary, style = MaterialTheme.typography.bodyMedium) }
                    Spacer(Modifier.height(12.dp))
                }
                LaCard {
                    Text(stringResource(R.string.schedule_name), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    NameField(f.name, vm::setName, stringResource(R.string.schedule_name_hint))
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TimeBox(stringResource(R.string.schedule_start), TimeFormat.minuteOfDay(f.startMinute, locale), Modifier.weight(1f)) { picking = "start" }
                        TimeBox(stringResource(R.string.schedule_end), TimeFormat.minuteOfDay(f.endMinute, locale), Modifier.weight(1f)) { picking = "end" }
                    }
                    if (f.endMinute < f.startMinute) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.schedule_overnight), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                    } else if (f.endMinute == f.startMinute) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.schedule_all_day), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                    }
                }
                Spacer(Modifier.height(12.dp))
                LaCard {
                    Text(stringResource(R.string.schedule_days), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..7).forEach { d ->
                            DayChip(TimeFormat.dayShort(d, locale), d in f.days, Modifier.weight(1f)) { vm.toggleDay(d) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val presetSel = when (f.days) {
                        (1..7).toSet() -> 1
                        (1..5).toSet() -> 2
                        setOf(6, 7) -> 3
                        else -> 0
                    }
                    ChipScroller(
                        listOf(
                            1 to stringResource(R.string.days_every),
                            2 to stringResource(R.string.days_weekdays),
                            3 to stringResource(R.string.days_weekend),
                        ),
                        presetSel,
                    ) { p ->
                        vm.setDays(
                            when (p) {
                                1 -> (1..7).toSet()
                                2 -> (1..5).toSet()
                                else -> setOf(6, 7)
                            },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                BlockModeCard(
                    allowOnly = f.allowOnly,
                    onMode = { vm.setAllowOnly(it) },
                    allowlists = state.allowlists,
                    allowlistId = f.allowlistId,
                    onAllowlist = { vm.setAllowlist(it) },
                )
                SectionLabel(stringResource(R.string.sites_to_block) + " (${f.sites.size})")
                SiteChecklist(state.websites, f.sites, state.siteFilterOn) { vm.toggleSite(it) }
                if (!f.allowOnly) {
                    SectionLabel(stringResource(R.string.apps_to_block) + " (${f.apps.size})")
                    SearchField(f.query, vm::setQuery, stringResource(R.string.picker_search))
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (!f.allowOnly && state.loading) {
                item { Text(stringResource(R.string.picker_loading), color = La.colors.textSecondary, modifier = Modifier.padding(16.dp)) }
            }
            if (!f.allowOnly) {
                items(state.apps, key = { it.packageName }) { app ->
                    AppCheckRow(app.packageName, app.label, checked = app.packageName in f.apps) { vm.toggleApp(app.packageName) }
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .background(La.colors.background)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Column {
                if (!f.valid && !state.loading) {
                    Text(stringResource(if (f.allowOnly && f.allowlistId == null) R.string.mode_need_list else R.string.schedule_invalid), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                    Spacer(Modifier.height(8.dp))
                }
                LaButton(
                    stringResource(R.string.btn_save),
                    onClick = { if (f.valid && !state.locked) vm.save(onClose) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    picking?.let { which ->
        TimePickDialog(
            initialMinute = if (which == "start") f.startMinute else f.endMinute,
            title = stringResource(if (which == "start") R.string.schedule_start else R.string.schedule_end),
            onConfirm = { m ->
                if (which == "start") vm.setStart(m) else vm.setEnd(m)
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_delete_schedule_title, f.name),
            text = stringResource(R.string.confirm_delete_schedule_desc),
            confirmLabel = stringResource(R.string.btn_delete),
            onConfirm = {
                confirmDelete = false
                vm.delete(onClose)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun NameField(value: String, onChange: (String) -> Unit, hint: String) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(La.colors.surface)
            .border(1.dp, La.colors.border, shape)
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = La.colors.textPrimary),
            cursorBrush = SolidColor(La.colors.textPrimary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TimeBox(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(La.colors.surface)
            .border(1.dp, La.colors.border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall, color = La.colors.textPrimary)
    }
}

@Composable
private fun DayChip(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(if (on) La.colors.accent else La.colors.surface)
            .border(1.dp, if (on) La.colors.accent else La.colors.border, CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label.take(3),
            style = MaterialTheme.typography.labelMedium,
            color = if (on) La.colors.onAccent else La.colors.textPrimary,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickDialog(initialMinute: Int, title: String, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initialMinute / 60, initialMinute = initialMinute % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = La.colors.card,
        titleContentColor = La.colors.textPrimary,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = La.colors.surface,
                    selectorColor = La.colors.accent,
                    clockDialSelectedContentColor = La.colors.onAccent,
                    clockDialUnselectedContentColor = La.colors.textPrimary,
                    timeSelectorSelectedContainerColor = La.colors.accent,
                    timeSelectorUnselectedContainerColor = La.colors.surface,
                    timeSelectorSelectedContentColor = La.colors.onAccent,
                    timeSelectorUnselectedContentColor = La.colors.textPrimary,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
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
