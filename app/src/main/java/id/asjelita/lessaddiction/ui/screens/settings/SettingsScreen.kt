package id.asjelita.lessaddiction.ui.screens.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.mutableStateOf
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.screens.quick.CustomDurationDialog
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import id.asjelita.lessaddiction.engine.blocking.BlockAccessibilityService
import id.asjelita.lessaddiction.ui.components.AccessibilityDisclosureDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.BuildConfigInfo
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.model.ThemeMode
import id.asjelita.lessaddiction.engine.AppLanguage
import id.asjelita.lessaddiction.engine.Permissions
import id.asjelita.lessaddiction.engine.analytics.Durations
import id.asjelita.lessaddiction.ui.components.ChipScroller
import id.asjelita.lessaddiction.ui.components.ChoiceRow
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.FeatureRow
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.LaSwitch
import id.asjelita.lessaddiction.ui.components.PhaseBadge
import id.asjelita.lessaddiction.ui.components.ScreenHeader
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.theme.La

private val INTERVALS = listOf(5, 10, 15, 30)
private const val CUSTOM = -1
private val LIMITS = listOf(30, 45, 60, 90, 120, 180, 240)

@Composable
fun SettingsScreen(onBackup: () -> Unit, vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val res = ctx.resources
    val s = state.settings
    val p = state.permissions

    var showDisclosure by remember { mutableStateOf(false) }
    var showOverlayDisclosure by remember { mutableStateOf(false) }
    var customInterval by remember { mutableStateOf(false) }
    if (showOverlayDisclosure) {
        ConfirmDialog(
            title = stringResource(R.string.overlay_disclosure_title),
            text = stringResource(R.string.overlay_disclosure_body),
            confirmLabel = stringResource(R.string.btn_agree_open),
            onConfirm = {
                showOverlayDisclosure = false
                runCatching {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            onDismiss = { showOverlayDisclosure = false },
        )
    }
    if (customInterval) {
        CustomDurationDialog(
            initial = s.reminderIntervalMin,
            max = 120,
            onConfirm = {
                vm.setInterval(it)
                customInterval = false
            },
            onDismiss = { customInterval = false },
        )
    }
    if (showDisclosure) {
        AccessibilityDisclosureDialog(
            onAgree = {
                showDisclosure = false
                BlockAccessibilityService.openSettings(ctx)
            },
            onDismiss = { showDisclosure = false },
        )
    }

    LifecycleResumeEffect(Unit) {
        vm.refreshPermissions()
        onPauseOrDispose { }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshPermissions()
    }
    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            ctx.startActivity(Permissions.notificationSettingsIntent(ctx))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        ScreenHeader(stringResource(R.string.settings_title))

        // --- Pengingat sosmed (fitur dari Pengingat Sosmed) ---
        SectionLabel(stringResource(R.string.section_reminder))
        LaCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.reminder_enable), style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.reminder_enable_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                }
                Spacer(Modifier.width(12.dp))
                LaSwitch(s.reminderEnabled) { on ->
                    if (on && !p.usageAccess) {
                        Permissions.openUsageAccess(ctx)
                    }
                    if (on && !p.notifications) askNotifications()
                    vm.setReminderEnabled(on)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.reminder_interval), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(8.dp))
            val custom = s.reminderIntervalMin !in INTERVALS
            ChipScroller(
                INTERVALS.map { it to Durations.formatMinutes(res, it) } +
                    (CUSTOM to (if (custom) Durations.formatMinutes(res, s.reminderIntervalMin) else stringResource(R.string.duration_custom))),
                if (custom) CUSTOM else s.reminderIntervalMin,
            ) { v ->
                if (v == CUSTOM) {
                    customInterval = true
                } else {
                    vm.setInterval(v)
                }
            }
            Spacer(Modifier.height(16.dp))
            // Pengingat di atas aplikasi (overlay)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.reminder_overlay), style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.reminder_overlay_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                }
                Spacer(Modifier.width(12.dp))
                LaSwitch(s.reminderOverlay) { on ->
                    vm.setReminderOverlay(on)
                    if (on && !p.overlay) showOverlayDisclosure = true
                }
            }
            if (s.reminderOverlay && !p.overlay) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.reminder_overlay_needs),
                        style = MaterialTheme.typography.bodyMedium,
                        color = La.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    LaButton(stringResource(R.string.btn_allow), onClick = { showOverlayDisclosure = true }, primary = false)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.reminder_limit), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(8.dp))
            ChipScroller(LIMITS.map { it to Durations.formatMinutes(res, it) }, s.dailyLimitMin) { vm.setDailyLimit(it) }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.reminder_apps), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            if (state.socialApps.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.reminder_no_apps), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary)
            }
            state.socialApps.forEach { app ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(app.label, style = MaterialTheme.typography.bodyLarge, color = La.colors.textPrimary, modifier = Modifier.weight(1f))
                    LaSwitch(app.packageName in s.socialApps) { vm.setSocialApp(app.packageName, it) }
                }
            }
        }

        // --- Izin ---
        SectionLabel(stringResource(R.string.section_permissions))
        LaCard(padding = 8.dp) {
            Column(Modifier.padding(horizontal = 10.dp)) {
                PermissionRow(R.drawable.ic_insights, R.string.perm_usage, R.string.perm_usage_desc, p.usageAccess) {
                    Permissions.openUsageAccess(ctx)
                }
                Divider()
                PermissionRow(R.drawable.ic_bell, R.string.perm_notif, R.string.perm_notif_desc, p.notifications) {
                    askNotifications()
                }
                Divider()
                PermissionRow(R.drawable.ic_bolt, R.string.perm_battery, R.string.perm_battery_desc, p.batteryUnrestricted) {
                    ctx.startActivity(Permissions.appInfoIntent(ctx))
                }
                Divider()
                PermissionRow(R.drawable.ic_block, R.string.perm_accessibility, R.string.perm_accessibility_desc, p.accessibility) {
                    showDisclosure = true
                }
                Divider()
                PermissionRow(R.drawable.ic_bell, R.string.perm_overlay, R.string.perm_overlay_desc, p.overlay) {
                    showOverlayDisclosure = true
                }
                Divider()
                FeatureRow(R.drawable.ic_globe, stringResource(R.string.perm_vpn), stringResource(R.string.perm_vpn_desc)) {
                    Text(
                        stringResource(if (p.vpnRunning) R.string.vpn_status_on else R.string.vpn_status_off),
                        style = MaterialTheme.typography.labelLarge,
                        color = La.colors.textSecondary,
                    )
                }
            }
        }

        // --- Tampilan ---
        SectionLabel(stringResource(R.string.section_appearance))
        LaCard {
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(8.dp))
            ChoiceRow(
                options = listOf(
                    ThemeMode.DARK to stringResource(R.string.theme_dark),
                    ThemeMode.LIGHT to stringResource(R.string.theme_light),
                    ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                ),
                selected = s.themeMode,
                onSelect = { vm.setTheme(it) },
            )
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.widget_text_color), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(8.dp))
            ChoiceRow(
                options = listOf(true to stringResource(R.string.widget_text_dark), false to stringResource(R.string.widget_text_light)),
                selected = s.widgetDarkText,
                onSelect = { vm.setWidgetDarkText(it) },
            )
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.widget_text_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.section_language), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            Spacer(Modifier.height(8.dp))
            if (AppLanguage.supported) {
                val lang = remember(state) { AppLanguage.current(ctx) }
                ChoiceRow(
                    options = listOf(
                        "id" to stringResource(R.string.lang_id),
                        "en" to stringResource(R.string.lang_en),
                        "" to stringResource(R.string.lang_system),
                    ),
                    selected = lang,
                    onSelect = { AppLanguage.set(ctx, it) },
                )
            } else {
                Text(stringResource(R.string.lang_old_android), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary)
            }
        }

        // --- Data ---
        SectionLabel(stringResource(R.string.section_data))
        LaCard(padding = 8.dp) {
            Column(Modifier.padding(horizontal = 10.dp)) {
                FeatureRow(R.drawable.ic_backup, stringResource(R.string.backup_title), stringResource(R.string.backup_file_desc), onClick = onBackup) {
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = La.colors.textSecondary)
                }
            }
        }

        // --- Tentang ---
        SectionLabel(stringResource(R.string.section_about))
        LaCard {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.about_version, BuildConfigInfo.versionName(ctx)),
                style = MaterialTheme.typography.bodyMedium,
                color = La.colors.textSecondary,
            )
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.about_privacy), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun PermissionRow(icon: Int, title: Int, desc: Int, granted: Boolean, onOpen: () -> Unit) {
    FeatureRow(icon, stringResource(title), stringResource(desc), onClick = if (granted) null else onOpen) {
        Text(
            stringResource(if (granted) R.string.perm_granted else R.string.btn_open),
            style = MaterialTheme.typography.labelLarge,
            color = if (granted) La.colors.textSecondary else La.colors.textPrimary,
        )
    }
}
