package id.asjelita.lessaddiction.ui.screens.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.data.db.TaskEntity
import id.asjelita.lessaddiction.data.tasks.TaskRepository
import id.asjelita.lessaddiction.ui.common.container
import id.asjelita.lessaddiction.ui.components.CheckCircle
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.LaSwitch
import id.asjelita.lessaddiction.ui.components.SearchField
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.TopBar
import id.asjelita.lessaddiction.ui.theme.La
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TasksUiState(
    val loading: Boolean = true,
    val open: List<TaskEntity> = emptyList(),
    val done: List<TaskEntity> = emptyList(),
    val showInPopups: Boolean = true,
)

class TasksViewModel(private val c: AppContainer) : ViewModel() {
    val state: StateFlow<TasksUiState> = combine(c.tasks.all, c.settings.settings) { list, s ->
        TasksUiState(false, list.filter { !it.done }, list.filter { it.done }, s.showTasksInPopups)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    fun add(text: String) = viewModelScope.launch { c.tasks.add(text) }
    fun edit(id: Long, text: String) = viewModelScope.launch { c.tasks.edit(id, text) }
    fun setDone(id: Long, done: Boolean) = viewModelScope.launch { c.tasks.setDone(id, done) }
    fun delete(id: Long) = viewModelScope.launch { c.tasks.delete(id) }
    fun clearDone() = viewModelScope.launch { c.tasks.clearDone() }
    fun setShowInPopups(on: Boolean) = viewModelScope.launch { c.settings.setShowTasksInPopups(on) }

    companion object {
        val Factory = viewModelFactory { initializer { TasksViewModel(container()) } }
    }
}

/** Pengingat tugas: tulis, centang selesai, ubah, hapus. */
@Composable
fun TasksScreen(onBack: () -> Unit, vm: TasksViewModel = viewModel(factory = TasksViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var deleting by remember { mutableStateOf<TaskEntity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    fun submit() {
        if (input.isNotBlank()) {
            vm.add(input)
            input = ""
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tasks_title), onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
            item {
                // Tulis tugas baru
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        TaskInput(input, { input = it.take(TaskRepository.MAX_LEN) }, stringResource(R.string.tasks_add_hint)) { submit() }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(La.colors.accent)
                            .clickable(role = Role.Button) { submit() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_plus), contentDescription = stringResource(R.string.tasks_add), tint = La.colors.onAccent)
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (!state.loading && state.open.isEmpty() && state.done.isEmpty()) {
                    EmptyState(
                        icon = R.drawable.ic_check,
                        title = stringResource(R.string.tasks_empty_title),
                        description = stringResource(R.string.tasks_empty_desc),
                    )
                } else if (state.open.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.tasks_open_count, state.open.size))
                }
            }
            items(state.open, key = { it.id }) { t ->
                TaskRow(t, onToggle = { vm.setDone(t.id, true) }, onEdit = { editing = t }, onDelete = { deleting = t })
            }
            if (state.done.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel(stringResource(R.string.tasks_done_section, state.done.size), Modifier.weight(1f))
                        TextButton(onClick = { confirmClear = true }) {
                            Text(stringResource(R.string.tasks_clear_done), color = La.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                items(state.done, key = { it.id }) { t ->
                    TaskRow(t, onToggle = { vm.setDone(t.id, false) }, onEdit = { editing = t }, onDelete = { deleting = t })
                }
            }
            item {
                Spacer(Modifier.height(20.dp))
                LaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.tasks_show_in_popups), style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(stringResource(R.string.tasks_show_in_popups_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                        }
                        Spacer(Modifier.width(12.dp))
                        LaSwitch(state.showInPopups) { vm.setShowInPopups(it) }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }

    editing?.let { t ->
        var text by remember(t.id) { mutableStateOf(t.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = La.colors.card,
            titleContentColor = La.colors.textPrimary,
            title = { Text(stringResource(R.string.tasks_edit), style = MaterialTheme.typography.titleMedium) },
            text = { SearchField(text, { text = it.take(TaskRepository.MAX_LEN) }, stringResource(R.string.tasks_add_hint), showIcon = false) },
            confirmButton = {
                TextButton(onClick = {
                    vm.edit(t.id, text)
                    editing = null
                }) { Text(stringResource(R.string.btn_save), color = La.colors.textPrimary, style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) {
                    Text(stringResource(R.string.btn_cancel), color = La.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }
    deleting?.let { t ->
        ConfirmDialog(
            title = stringResource(R.string.confirm_remove_title, t.text.take(40)),
            text = stringResource(R.string.tasks_delete_desc),
            confirmLabel = stringResource(R.string.btn_delete),
            onConfirm = {
                vm.delete(t.id)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.tasks_confirm_clear_title),
            text = stringResource(R.string.tasks_confirm_clear_desc),
            confirmLabel = stringResource(R.string.tasks_clear_done),
            onConfirm = {
                vm.clearDone()
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun TaskRow(t: TaskEntity, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onEdit)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(CircleShape)
                .clickable(role = Role.Checkbox, onClick = onToggle)
                .padding(4.dp),
        ) { CheckCircle(t.done) }
        Spacer(Modifier.width(12.dp))
        Text(
            t.text,
            style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (t.done) TextDecoration.LineThrough else null),
            color = if (t.done) La.colors.textSecondary else La.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painterResource(R.drawable.ic_close),
            contentDescription = stringResource(R.string.btn_delete),
            tint = La.colors.textSecondary,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onDelete)
                .padding(8.dp)
                .size(18.dp),
        )
    }
}

@Composable
private fun TaskInput(value: String, onChange: (String) -> Unit, hint: String, onDone: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(La.colors.card)
            .border(1.dp, La.colors.border, shape)
            .padding(horizontal = 14.dp, vertical = 15.dp),
    ) {
        if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = La.colors.textPrimary),
            cursorBrush = SolidColor(La.colors.textPrimary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
