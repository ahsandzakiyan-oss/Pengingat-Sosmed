package id.asjelita.lessaddiction.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.blocking.SessionSpec
import id.asjelita.lessaddiction.ui.common.TimeFormat
import id.asjelita.lessaddiction.ui.theme.La
import kotlinx.coroutines.delay

/** Jam yang berdetak tiap detik selama composable tampil. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    return now
}

/** Kartu sesi Blokir Cepat / fokus yang sedang berjalan, dengan hitung mundur. */
@Composable
fun ActiveSessionCard(session: SessionSpec, onEnd: () -> Unit) {
    val now = rememberNow()
    val locale = LocalConfiguration.current.locales[0]
    val total = (session.plannedEndAt - session.startedAt).coerceAtLeast(1)
    val left = session.plannedEndAt - now
    var confirm by remember { mutableStateOf(false) }

    LaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (session.kind == "FOCUS") R.string.focus_title else R.string.quick_title),
                style = MaterialTheme.typography.titleMedium,
                color = La.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (session.strict) StatusPill(stringResource(R.string.strict_badge), active = true)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            TimeFormat.countdown(left),
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 48.sp, fontWeight = FontWeight.Light),
            color = La.colors.textPrimary,
        )
        Spacer(Modifier.height(12.dp))
        ThinProgress((now - session.startedAt).toFloat() / total)
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.session_ends_at, TimeFormat.clock(session.plannedEndAt, locale)) +
                " · " + stringResource(R.string.session_apps, session.apps.size),
            style = MaterialTheme.typography.bodyMedium,
            color = La.colors.textSecondary,
        )
        Spacer(Modifier.height(14.dp))
        LaButton(
            stringResource(if (session.strict) R.string.btn_emergency else R.string.btn_end_session),
            onClick = { confirm = true },
            primary = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (confirm) {
        if (session.strict) {
            EmergencyEndDialog(onConfirm = { confirm = false; onEnd() }, onDismiss = { confirm = false })
        } else {
            ConfirmDialog(
                title = stringResource(R.string.confirm_end_title),
                text = stringResource(R.string.confirm_end_desc),
                confirmLabel = stringResource(R.string.btn_end_session),
                onConfirm = { confirm = false; onEnd() },
                onDismiss = { confirm = false },
            )
        }
    }
}

/** Akhiri darurat: harus menunggu 30 detik sebelum tombol aktif. */
@Composable
fun EmergencyEndDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var seconds by remember { mutableIntStateOf(30) }
    LaunchedEffect(Unit) {
        while (seconds > 0) {
            delay(1_000)
            seconds--
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = La.colors.card,
        titleContentColor = La.colors.textPrimary,
        textContentColor = La.colors.textSecondary,
        title = { Text(stringResource(R.string.emergency_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text(stringResource(R.string.emergency_desc), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.confirm_end_desc), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = seconds == 0) {
                Text(
                    if (seconds > 0) stringResource(R.string.emergency_wait, seconds) else stringResource(R.string.btn_end_session),
                    color = if (seconds > 0) La.colors.textSecondary else La.colors.textPrimary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = La.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}

/** Baris aplikasi dengan tanda centang. */
@Composable
fun AppCheckRow(packageName: String, label: String, checked: Boolean, enabled: Boolean = true, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggle)
            .padding(vertical = 9.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName, size = 38.dp)
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) La.colors.textPrimary else La.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        CheckCircle(checked)
    }
}

@Composable
fun CheckCircle(checked: Boolean) {
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (checked) La.colors.accent else La.colors.background)
            .border(1.5.dp, if (checked) La.colors.accent else La.colors.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = La.colors.onAccent, modifier = Modifier.size(16.dp))
        }
    }
}

/** Bilah judul dengan tombol kembali. */
@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(
            painterResource(R.drawable.ic_back),
            contentDescription = stringResource(R.string.btn_back),
            tint = La.colors.textPrimary,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .padding(12.dp)
                .size(22.dp),
        )
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = La.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}
