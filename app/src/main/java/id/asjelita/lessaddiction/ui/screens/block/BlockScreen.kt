package id.asjelita.lessaddiction.ui.screens.block

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import id.asjelita.lessaddiction.ui.common.TimeFormat
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.data.db.BlockedAppEntity
import id.asjelita.lessaddiction.engine.blocking.BlockAccessibilityService
import id.asjelita.lessaddiction.ui.components.AccessibilityDisclosureDialog
import id.asjelita.lessaddiction.ui.components.AppIcon
import id.asjelita.lessaddiction.ui.components.ChoiceRow
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.FeatureRow
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.LaSwitch
import id.asjelita.lessaddiction.ui.components.PhaseBadge
import id.asjelita.lessaddiction.ui.components.ScreenHeader
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.theme.La

private enum class BlockTab { APPS, WEBSITES }

@Composable
fun BlockScreen(onAddApps: () -> Unit, vm: BlockViewModel = viewModel(factory = BlockViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var tab by rememberSaveable { mutableStateOf(BlockTab.APPS) }
    var showDisclosure by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<BlockedAppEntity?>(null) }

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
        ScreenHeader(stringResource(R.string.block_title), stringResource(R.string.block_subtitle))
        ChoiceRow(
            options = listOf(
                BlockTab.APPS to stringResource(R.string.tab_apps),
                BlockTab.WEBSITES to stringResource(R.string.tab_websites),
            ),
            selected = tab,
            onSelect = { tab = it },
        )
        Spacer(Modifier.height(16.dp))

        if (state.locked) {
            LaCard {
                Text(
                    stringResource(R.string.locked_banner, TimeFormat.clock(state.lockedUntil, locale)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = La.colors.textPrimary,
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        when (tab) {
            BlockTab.APPS -> {
                // Saklar utama blokir
                LaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.block_toggle), style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(stringResource(R.string.block_toggle_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                        }
                        Spacer(Modifier.width(12.dp))
                        LaSwitch(state.blockingActive) { on ->
                            if (on) {
                                vm.setBlocking(true)
                                if (!state.accessibilityOn) showDisclosure = true
                            } else if (!state.locked) {
                                confirmOff = true
                            }
                        }
                    }
                    if (!state.loading && !state.accessibilityOn) {
                        Spacer(Modifier.height(14.dp))
                        Divider()
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.block_needs_a11y), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary)
                        Spacer(Modifier.height(12.dp))
                        LaButton(
                            stringResource(R.string.btn_enable_a11y),
                            onClick = { showDisclosure = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (!state.loading && state.apps.isEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    EmptyState(
                        icon = R.drawable.ic_apps,
                        title = stringResource(R.string.block_apps_empty_title),
                        description = stringResource(R.string.block_apps_empty_desc),
                    ) {
                        LaButton(stringResource(R.string.btn_add_apps), onClick = onAddApps, icon = R.drawable.ic_plus)
                    }
                } else if (state.apps.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.block_list_title, state.apps.count { it.enabled }))
                    LaCard(padding = 14.dp) {
                        state.apps.forEachIndexed { i, app ->
                            if (i > 0) Divider()
                            BlockedAppRow(
                                app = app,
                                locked = state.locked,
                                onToggle = { vm.setEnabled(app.packageName, it) },
                                onRemove = { confirmRemove = app },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    LaButton(
                        stringResource(R.string.btn_add_apps),
                        onClick = onAddApps,
                        primary = false,
                        icon = R.drawable.ic_plus,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.block_essentials_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = La.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(14.dp))
                LaCard(padding = 8.dp) {
                    Column(Modifier.padding(horizontal = 10.dp)) {
                        FeatureRow(
                            icon = R.drawable.ic_shield,
                            title = stringResource(R.string.allowlist_title),
                            description = stringResource(R.string.allowlist_desc),
                        ) { PhaseBadge(4) }
                    }
                }
            }
            BlockTab.WEBSITES -> {
                EmptyState(
                    icon = R.drawable.ic_globe,
                    title = stringResource(R.string.block_sites_empty_title),
                    description = stringResource(R.string.block_sites_empty_desc),
                ) {
                    LaButton(stringResource(R.string.btn_add_site), onClick = {}, icon = R.drawable.ic_plus, phase = 4)
                }
            }
        }
        Spacer(Modifier.height(28.dp))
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
    if (confirmOff) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_off_title),
            text = stringResource(R.string.confirm_off_desc),
            confirmLabel = stringResource(R.string.btn_turn_off),
            onConfirm = {
                confirmOff = false
                vm.setBlocking(false)
            },
            onDismiss = { confirmOff = false },
        )
    }
    confirmRemove?.let { app ->
        ConfirmDialog(
            title = stringResource(R.string.confirm_remove_title, app.label),
            text = stringResource(R.string.confirm_remove_desc),
            confirmLabel = stringResource(R.string.block_remove),
            onConfirm = {
                confirmRemove = null
                vm.remove(app.packageName)
            },
            onDismiss = { confirmRemove = null },
        )
    }
}

@Composable
private fun BlockedAppRow(app: BlockedAppEntity, locked: Boolean, onToggle: (Boolean) -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.packageName, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            app.label,
            style = MaterialTheme.typography.titleSmall,
            color = if (app.enabled) La.colors.textPrimary else La.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!locked) {
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.block_remove),
                tint = La.colors.textSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onRemove)
                    .padding(8.dp)
                    .size(18.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        LaSwitch(app.enabled) { on -> if (on || !locked) onToggle(on) }
    }
}
