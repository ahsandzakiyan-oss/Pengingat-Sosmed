package id.asjelita.lessaddiction.ui.screens.allowlist

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.ui.components.AppCheckRow
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.FeatureRow
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.SearchField
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.TopBar
import id.asjelita.lessaddiction.ui.theme.La

/** Daftar semua daftar diizinkan. */
@Composable
fun AllowlistsScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    vm: AllowlistsViewModel = viewModel(factory = AllowlistsViewModel.Factory),
) {
    val lists by vm.lists.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.allowlist_title), onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text(stringResource(R.string.allowlist_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(16.dp))
            val items = lists
            if (items != null && items.isEmpty()) {
                EmptyState(
                    icon = R.drawable.ic_shield,
                    title = stringResource(R.string.allowlist_empty_title),
                    description = stringResource(R.string.allowlist_empty_desc),
                ) {
                    LaButton(stringResource(R.string.allowlist_new), onClick = { onEdit(0) }, icon = R.drawable.ic_plus)
                }
            } else if (items != null) {
                items.forEach { l ->
                    LaCard(padding = 8.dp, onClick = { onEdit(l.list.id) }) {
                        Column(Modifier.padding(horizontal = 10.dp)) {
                            FeatureRow(
                                icon = R.drawable.ic_shield,
                                title = l.list.name,
                                description = stringResource(R.string.allowlist_apps_count, l.apps.size),
                            ) {
                                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = La.colors.textSecondary)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                LaButton(
                    stringResource(R.string.allowlist_new),
                    onClick = { onEdit(0) },
                    primary = false,
                    icon = R.drawable.ic_plus,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.block_essentials_note), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** Membuat atau mengubah satu daftar diizinkan. */
@Composable
fun AllowlistEditorScreen(id: Long, onClose: () -> Unit) {
    val vm: AllowlistEditorViewModel = viewModel(key = "allowlist-$id", factory = AllowlistEditorViewModel.factory(id))
    val state by vm.state.collectAsStateWithLifecycle()
    val f = state.form
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(if (state.isNew) R.string.allowlist_new else R.string.allowlist_edit), onClose) {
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
                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(La.colors.surface)
                            .border(1.dp, La.colors.border, shape)
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                    ) {
                        if (f.name.isEmpty()) {
                            Text(stringResource(R.string.allowlist_name_hint), style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary)
                        }
                        BasicTextField(
                            value = f.name,
                            onValueChange = vm::setName,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = La.colors.textPrimary),
                            cursorBrush = SolidColor(La.colors.textPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                SectionLabel(stringResource(R.string.allowlist_apps) + " (${f.apps.size})")
                SearchField(f.query, vm::setQuery, stringResource(R.string.picker_search))
                Spacer(Modifier.height(8.dp))
            }
            if (state.loading) {
                item { Text(stringResource(R.string.picker_loading), color = La.colors.textSecondary, modifier = Modifier.padding(16.dp)) }
            }
            items(state.apps, key = { it.packageName }) { app ->
                AppCheckRow(app.packageName, app.label, checked = app.packageName in f.apps) { vm.toggle(app.packageName) }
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
                    Text(stringResource(R.string.allowlist_invalid), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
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

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_delete_schedule_title, f.name),
            text = stringResource(R.string.allowlist_delete_desc),
            confirmLabel = stringResource(R.string.btn_delete),
            onConfirm = {
                confirmDelete = false
                vm.delete(onClose)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
