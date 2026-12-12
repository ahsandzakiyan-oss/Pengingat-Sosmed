package id.asjelita.lessaddiction.ui.screens.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.engine.Permissions
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.FeatureRow
import id.asjelita.lessaddiction.ui.components.IconBubble
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.theme.La

/** Perkenalan singkat 3 langkah: tujuan, privasi, dan izin. */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val last = 2

    Column(
        Modifier
            .fillMaxSize()
            .background(La.colors.background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(last + 1) { i ->
                    Box(
                        Modifier
                            .size(width = if (i == page) 22.dp else 8.dp, height = 8.dp)
                            .clip(CircleShape)
                            .background(if (i == page) La.colors.accent else La.colors.track),
                    )
                }
            }
            if (page < last) {
                Text(
                    stringResource(R.string.btn_skip),
                    style = MaterialTheme.typography.labelLarge,
                    color = La.colors.textSecondary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { page = last }
                        .padding(8.dp),
                )
            }
        }

        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "onboarding",
        ) { p ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                when (p) {
                    0 -> Intro(R.drawable.ic_focus, R.string.ob_welcome_title, R.string.ob_welcome_desc, showTagline = true)
                    1 -> Intro(R.drawable.ic_shield, R.string.ob_privacy_title, R.string.ob_privacy_desc)
                    else -> PermissionsPage()
                }
            }
        }

        LaButton(
            stringResource(if (page < last) R.string.btn_next else R.string.btn_start),
            onClick = { if (page < last) page++ else onFinish() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun Intro(icon: Int, title: Int, desc: Int, showTagline: Boolean = false) {
    IconBubble(icon, size = 72.dp)
    Spacer(Modifier.height(28.dp))
    Text(stringResource(title), style = MaterialTheme.typography.displaySmall, color = La.colors.textPrimary)
    Spacer(Modifier.height(14.dp))
    Text(stringResource(desc), style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary)
    if (showTagline) {
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.tagline), style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
    }
}

@Composable
private fun PermissionsPage() {
    val ctx = LocalContext.current
    var usage by remember { mutableStateOf(Permissions.hasUsageAccess(ctx)) }
    var notif by remember { mutableStateOf(Permissions.hasNotifications(ctx)) }
    LifecycleResumeEffect(Unit) {
        usage = Permissions.hasUsageAccess(ctx)
        notif = Permissions.hasNotifications(ctx)
        onPauseOrDispose { }
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notif = Permissions.hasNotifications(ctx)
    }

    Text(stringResource(R.string.ob_perm_title), style = MaterialTheme.typography.headlineMedium, color = La.colors.textPrimary)
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.ob_perm_desc), style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary)
    Spacer(Modifier.height(20.dp))
    LaCard(padding = 8.dp) {
        Column(Modifier.padding(horizontal = 10.dp)) {
            FeatureRow(
                R.drawable.ic_insights,
                stringResource(R.string.perm_usage),
                stringResource(R.string.perm_usage_desc),
                onClick = if (usage) null else ({ Permissions.openUsageAccess(ctx) }),
            ) { Status(usage) }
            Divider()
            FeatureRow(
                R.drawable.ic_bell,
                stringResource(R.string.perm_notif),
                stringResource(R.string.perm_notif_desc),
                onClick = if (notif) {
                    null
                } else {
                    {
                        if (Build.VERSION.SDK_INT >= 33) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            ctx.startActivity(Permissions.notificationSettingsIntent(ctx))
                        }
                    }
                },
            ) { Status(notif) }
            Divider()
            FeatureRow(
                R.drawable.ic_block,
                stringResource(R.string.perm_accessibility),
                stringResource(R.string.ob_a11y_later),
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.need_usage_restricted), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
}

@Composable
private fun Status(granted: Boolean) {
    Text(
        stringResource(if (granted) R.string.perm_granted else R.string.btn_open),
        style = MaterialTheme.typography.labelLarge,
        color = if (granted) La.colors.textSecondary else La.colors.textPrimary,
    )
    Spacer(Modifier.width(2.dp))
}
