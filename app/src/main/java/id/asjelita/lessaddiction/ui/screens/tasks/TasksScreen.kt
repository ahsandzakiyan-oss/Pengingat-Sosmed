package id.asjelita.lessaddiction.ui.screens.tasks

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
import id.asjelita.lessaddiction.data.tasks.VoiceNotes
import id.asjelita.lessaddiction.data.tasks.VoicePlayer
import id.asjelita.lessaddiction.data.tasks.VoiceRecorder
import id.asjelita.lessaddiction.ui.common.app
import id.asjelita.lessaddiction.ui.components.CheckCircle
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.LaSwitch
import id.asjelita.lessaddiction.ui.components.SearchField
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.TopBar
import id.asjelita.lessaddiction.ui.theme.La
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Status rekam dan putar pesan suara. */
data class VoiceUi(
    /** Waktu mulai merekam (elapsedRealtime), atau null bila tidak sedang merekam. */
    val recordingSince: Long? = null,
    /** Rekaman yang sudah jadi tetapi belum dipasang ke tugas. */
    val pendingFile: String? = null,
    val pendingMs: Long = 0,
    /** File yang sedang diputar. */
    val playing: String? = null,
    val failed: Boolean = false,
)

data class TasksUiState(
    val loading: Boolean = true,
    val open: List<TaskEntity> = emptyList(),
    val done: List<TaskEntity> = emptyList(),
    val showInPopups: Boolean = true,
    val voice: VoiceUi = VoiceUi(),
)

class TasksViewModel(private val application: Application, private val c: AppContainer) : ViewModel() {
    private val recorder = VoiceRecorder(application)
    private val player = VoicePlayer(application)
    private val voice = MutableStateFlow(VoiceUi())

    val state: StateFlow<TasksUiState> = combine(c.tasks.all, c.settings.settings, voice) { list, s, v ->
        TasksUiState(false, list.filter { !it.done }, list.filter { it.done }, s.showTasksInPopups, v)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    /** Tambah tugas. Bila ada rekaman, judul boleh kosong (diisi [voiceLabel]). */
    fun add(text: String, voiceLabel: String) {
        if (voice.value.recordingSince != null) stopRecording()
        val v = voice.value
        val pending = v.pendingFile
        if (text.isBlank() && pending == null) return
        if (pending != null && v.playing == pending) stopPlaying()
        voice.update { it.copy(pendingFile = null, pendingMs = 0) }
        viewModelScope.launch {
            val ok = c.tasks.add(text.ifBlank { voiceLabel }, pending, v.pendingMs)
            if (!ok && pending != null) VoiceNotes.delete(application, pending)
        }
    }

    fun edit(id: Long, text: String) = viewModelScope.launch { c.tasks.edit(id, text) }

    fun setDone(id: Long, done: Boolean) {
        stopIfPlayingTask(id)
        viewModelScope.launch { c.tasks.setDone(id, done) }
    }

    fun delete(id: Long) {
        stopIfPlayingTask(id)
        viewModelScope.launch { c.tasks.delete(id) }
    }

    fun clearDone() = viewModelScope.launch { c.tasks.clearDone() }
    fun setShowInPopups(on: Boolean) = viewModelScope.launch { c.settings.setShowTasksInPopups(on) }

    // ---------- Pesan suara ----------
    fun startRecording() {
        stopPlaying()
        discardPending()
        val ok = recorder.start(onMaxReached = { stopRecording() })
        voice.update { it.copy(recordingSince = if (ok) SystemClock.elapsedRealtime() else null, failed = !ok) }
    }

    fun stopRecording() {
        val result = recorder.stop()
        voice.update { it.copy(recordingSince = null, pendingFile = result?.first, pendingMs = result?.second ?: 0) }
    }

    fun cancelRecording() {
        recorder.cancel()
        voice.update { it.copy(recordingSince = null) }
    }

    fun discardPending() {
        val f = voice.value.pendingFile ?: return
        if (voice.value.playing == f) stopPlaying()
        VoiceNotes.delete(application, f)
        voice.update { it.copy(pendingFile = null, pendingMs = 0) }
    }

    fun togglePlay(file: String) {
        if (voice.value.playing == file) {
            stopPlaying()
            return
        }
        val ok = player.play(file) { voice.update { it.copy(playing = null) } }
        voice.update { it.copy(playing = if (ok) file else null) }
    }

    fun stopPlaying() {
        player.stop()
        voice.update { it.copy(playing = null) }
    }

    fun clearFailure() = voice.update { it.copy(failed = false) }

    private fun stopIfPlayingTask(id: Long) {
        val playing = voice.value.playing ?: return
        val t = (state.value.open + state.value.done).firstOrNull { it.id == id }
        if (t?.audioFile == playing) stopPlaying()
    }

    override fun onCleared() {
        recorder.cancel()
        player.stop()
        voice.value.pendingFile?.let { VoiceNotes.delete(application, it) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val a = app()
                TasksViewModel(a, a.container)
            }
        }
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
    val ctx = LocalContext.current
    val v = state.voice
    val voiceLabel = stringResource(R.string.tasks_voice_default)
    var micDenied by remember { mutableStateOf(false) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micDenied = !granted
        if (granted) vm.startRecording()
    }

    fun startMic() {
        vm.clearFailure()
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            micDenied = false
            vm.startRecording()
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun submit() {
        if (input.isNotBlank() || v.pendingFile != null || v.recordingSince != null) {
            vm.add(input, voiceLabel)
            input = ""
        }
    }

    // Keluar dari layar: hentikan pemutaran; rekaman yang sedang berjalan disimpan sebagai rekaman tertunda.
    DisposableEffect(Unit) {
        onDispose {
            vm.stopPlaying()
            if (vm.state.value.voice.recordingSince != null) vm.stopRecording()
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tasks_title), onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
            item {
                // Tulis tugas baru, atau rekam pesan suara
                val since = v.recordingSince
                if (since != null) {
                    RecordingBar(since, onCancel = vm::cancelRecording, onStop = vm::stopRecording)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            TaskInput(
                                input,
                                { input = it.take(TaskRepository.MAX_LEN) },
                                stringResource(if (v.pendingFile != null) R.string.tasks_voice_title_hint else R.string.tasks_add_hint),
                            ) { submit() }
                        }
                        Spacer(Modifier.width(10.dp))
                        SquareButton(R.drawable.ic_mic, stringResource(R.string.tasks_voice_record), primary = false) { startMic() }
                        Spacer(Modifier.width(10.dp))
                        SquareButton(R.drawable.ic_plus, stringResource(R.string.tasks_add), primary = true) { submit() }
                    }
                }
                val pending = v.pendingFile
                if (pending != null && since == null) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VoicePill(v.pendingMs, playing = v.playing == pending) { vm.togglePlay(pending) }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.tasks_voice_ready),
                            style = MaterialTheme.typography.bodyMedium,
                            color = La.colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.tasks_voice_discard),
                            tint = La.colors.textSecondary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { vm.discardPending() }
                                .padding(8.dp)
                                .size(18.dp),
                        )
                    }
                }
                if (v.failed || micDenied) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(if (micDenied) R.string.tasks_voice_mic_denied else R.string.tasks_voice_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = La.colors.textPrimary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.tasks_voice_auto_delete), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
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
                TaskRow(
                    t,
                    playing = t.audioFile != null && v.playing == t.audioFile,
                    onPlay = { t.audioFile?.let { vm.togglePlay(it) } },
                    onToggle = { vm.setDone(t.id, true) },
                    onEdit = { editing = t },
                    onDelete = { deleting = t },
                )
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
                    TaskRow(
                        t,
                        playing = false,
                        onPlay = {},
                        onToggle = { vm.setDone(t.id, false) },
                        onEdit = { editing = t },
                        onDelete = { deleting = t },
                    )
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
private fun TaskRow(
    t: TaskEntity,
    playing: Boolean,
    onPlay: () -> Unit,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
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
        Column(Modifier.weight(1f)) {
            Text(
                t.text,
                style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (t.done) TextDecoration.LineThrough else null),
                color = if (t.done) La.colors.textSecondary else La.colors.textPrimary,
            )
            if (t.audioFile != null && !t.done) {
                Spacer(Modifier.height(8.dp))
                VoicePill(t.audioMs, playing, onPlay)
            }
        }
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

/** Tombol putar/berhenti pesan suara, dengan durasinya. */
@Composable
private fun VoicePill(ms: Long, playing: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(if (playing) La.colors.accent else La.colors.card)
            .border(1.dp, if (playing) La.colors.accent else La.colors.border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (playing) R.drawable.ic_stop else R.drawable.ic_play),
            contentDescription = stringResource(if (playing) R.string.tasks_voice_stop_play else R.string.tasks_voice_play),
            tint = if (playing) La.colors.onAccent else La.colors.textPrimary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            VoiceNotes.formatMs(ms),
            style = MaterialTheme.typography.labelLarge,
            color = if (playing) La.colors.onAccent else La.colors.textPrimary,
        )
    }
}

@Composable
private fun SquareButton(icon: Int, description: String, primary: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .size(52.dp)
            .clip(shape)
            .background(if (primary) La.colors.accent else La.colors.card)
            .border(1.dp, if (primary) La.colors.accent else La.colors.border, shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = description, tint = if (primary) La.colors.onAccent else La.colors.textPrimary)
    }
}

/** Sedang merekam: waktu berjalan, batal, dan selesai. */
@Composable
private fun RecordingBar(since: Long, onCancel: () -> Unit, onStop: () -> Unit) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(since) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    val elapsed = (now - since).coerceAtLeast(0)
    val shape = RoundedCornerShape(16.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .height(52.dp)
                .clip(shape)
                .background(La.colors.card)
                .border(1.dp, La.colors.border, shape)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Titik berkedip tiap setengah detik
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if ((elapsed / 500) % 2 == 0L) La.colors.textPrimary else La.colors.track),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.tasks_voice_recording, VoiceNotes.formatMs(elapsed)),
                style = MaterialTheme.typography.bodyLarge,
                color = La.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.tasks_voice_cancel),
                tint = La.colors.textSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onCancel)
                    .padding(8.dp)
                    .size(18.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        SquareButton(R.drawable.ic_stop, stringResource(R.string.tasks_voice_stop), primary = true, onClick = onStop)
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
