package id.asjelita.lessaddiction.ui.screens.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.data.backup.BackupRepository
import id.asjelita.lessaddiction.ui.common.TimeFormat
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.TopBar
import id.asjelita.lessaddiction.ui.theme.La

@Composable
fun BackupScreen(onBack: () -> Unit, vm: BackupViewModel = viewModel(factory = BackupViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export(uri)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.openFile(uri)
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.backup_title), onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text(stringResource(R.string.backup_screen_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)

            state.message?.let { m ->
                Spacer(Modifier.height(14.dp))
                LaCard {
                    Text(
                        stringResource(
                            when (m) {
                                BackupMessage.SAVED -> R.string.backup_saved
                                BackupMessage.EXPORTED -> R.string.backup_exported
                                BackupMessage.FAILED -> R.string.backup_failed
                                BackupMessage.INVALID -> R.string.backup_invalid
                                BackupMessage.RESTORED -> R.string.backup_restored
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = La.colors.textPrimary,
                    )
                }
            }
            if (state.locked) {
                Spacer(Modifier.height(14.dp))
                LaCard { Text(stringResource(R.string.backup_locked), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary) }
            }

            // Cadangan lokal
            SectionLabel(stringResource(R.string.backup_local_title))
            LaCard {
                Text(stringResource(R.string.backup_local_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                Spacer(Modifier.height(14.dp))
                LaButton(
                    stringResource(R.string.backup_create),
                    onClick = { if (!state.busy) vm.createLocal() },
                    icon = R.drawable.ic_backup,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                if (state.local.isEmpty()) {
                    Text(stringResource(R.string.backup_none), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                }
                state.local.forEachIndexed { i, b ->
                    if (i > 0) Divider()
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            TimeFormat.dateTime(b.createdAt, locale),
                            style = MaterialTheme.typography.bodyLarge,
                            color = La.colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { if (!state.busy && !state.locked) vm.openLocal(b) }) {
                            Text(
                                stringResource(R.string.backup_restore),
                                color = if (state.locked) La.colors.textSecondary else La.colors.textPrimary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // File
            SectionLabel(stringResource(R.string.backup_file_title))
            LaCard {
                Text(stringResource(R.string.backup_file_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                Spacer(Modifier.height(14.dp))
                LaButton(
                    stringResource(R.string.backup_export),
                    onClick = { if (!state.busy) exporter.launch(BackupRepository.suggestedFileName()) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                LaButton(
                    stringResource(R.string.backup_import),
                    onClick = { if (!state.busy && !state.locked) importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    primary = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.backup_perm_note), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(28.dp))
        }
    }

    state.pending?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.backup_confirm_title),
            text = stringResource(
                R.string.backup_confirm_desc,
                if (d.createdAt > 0) TimeFormat.dateTime(d.createdAt, locale) else "?",
                d.apps.size,
                d.sites.size,
                d.allowlists.size,
                d.schedules.size,
            ) + "\n\n" + stringResource(R.string.backup_perm_note),
            confirmLabel = stringResource(R.string.backup_restore),
            onConfirm = { vm.confirmRestore() },
            onDismiss = { vm.cancelRestore() },
        )
    }
}
