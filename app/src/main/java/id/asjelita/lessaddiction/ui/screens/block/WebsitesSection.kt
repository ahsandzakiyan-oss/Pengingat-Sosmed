package id.asjelita.lessaddiction.ui.screens.block

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.data.db.BlockedWebsiteEntity
import id.asjelita.lessaddiction.data.websites.WebsiteRepository
import id.asjelita.lessaddiction.engine.vpn.DnsVpnService
import id.asjelita.lessaddiction.ui.components.ChipScroller
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.LaSwitch
import id.asjelita.lessaddiction.ui.components.SearchField
import id.asjelita.lessaddiction.ui.components.SectionLabel
import id.asjelita.lessaddiction.ui.components.StatusPill
import id.asjelita.lessaddiction.ui.theme.La
import kotlinx.coroutines.launch

/** Isi tab "Situs" di layar Blokir. */
@Composable
fun WebsitesSection(vm: WebsitesViewModel = viewModel(factory = WebsitesViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var disclosure by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BlockedWebsiteEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<BlockedWebsiteEntity?>(null) }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) vm.turnOn()
    }

    // Saklar penyaring situs
    LaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.sites_toggle), style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.sites_toggle_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            }
            Spacer(Modifier.width(12.dp))
            LaSwitch(state.enabled) { on ->
                if (on) {
                    disclosure = true
                } else if (!state.locked) {
                    vm.turnOff()
                }
            }
        }
        if (state.enabled) {
            Spacer(Modifier.height(12.dp))
            StatusPill(
                stringResource(if (state.running) R.string.vpn_status_on else R.string.vpn_status_off),
                active = state.running,
            )
            if (state.failed) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.vpn_failed), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary)
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    if (!state.loading && state.sites.isEmpty()) {
        EmptyState(
            icon = R.drawable.ic_globe,
            title = stringResource(R.string.block_sites_empty_title),
            description = stringResource(R.string.block_sites_empty_desc),
        ) {
            LaButton(stringResource(R.string.btn_add_site), onClick = { adding = true }, icon = R.drawable.ic_plus)
        }
    } else if (state.sites.isNotEmpty()) {
        // Dikelompokkan per kategori
        val none = stringResource(R.string.category_none)
        state.sites.groupBy { it.category.ifBlank { none } }.forEach { (category, sites) ->
            SectionLabel("$category (${sites.size})")
            LaCard(padding = 14.dp) {
                sites.forEachIndexed { i, site ->
                    if (i > 0) Divider()
                    SiteRow(
                        site = site,
                        locked = state.locked,
                        onClick = { if (!state.locked) editing = site },
                        onToggle = { vm.setEnabled(site.id, it) },
                        onRemove = { removing = site },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LaButton(
            stringResource(R.string.btn_add_site),
            onClick = { adding = true },
            primary = false,
            icon = R.drawable.ic_plus,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    // Tambah cepat
    SectionLabel(stringResource(R.string.sites_presets))
    val presetLabels = mapOf(
        "Social" to stringResource(R.string.preset_Social),
        "Video" to stringResource(R.string.preset_Video),
        "News" to stringResource(R.string.preset_News),
        "Shopping" to stringResource(R.string.preset_Shopping),
    )
    ChipScroller(WebsiteRepository.PRESETS.keys.map { it to (presetLabels[it] ?: it) }, "") { key ->
        vm.addPreset(key, presetLabels[key] ?: key)
    }
    Spacer(Modifier.height(12.dp))
    Text(
        stringResource(R.string.sites_dns_note),
        style = MaterialTheme.typography.bodyMedium,
        color = La.colors.textSecondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )

    if (disclosure) {
        ConfirmDialog(
            title = stringResource(R.string.vpn_disclosure_title),
            text = stringResource(R.string.vpn_disclosure_body),
            confirmLabel = stringResource(R.string.btn_agree_open),
            onConfirm = {
                disclosure = false
                val intent = DnsVpnService.consentIntent(ctx)
                if (intent != null) consent.launch(intent) else vm.turnOn()
            },
            onDismiss = { disclosure = false },
        )
    }
    if (adding) {
        SiteDialog(
            title = stringResource(R.string.site_add_title),
            initialDomain = "",
            initialCategory = "",
            categories = state.sites.map { it.category }.filter { it.isNotBlank() }.distinct(),
            onSave = { d, c -> vm.add(d, c) },
            onDismiss = { adding = false },
        )
    }
    editing?.let { site ->
        SiteDialog(
            title = stringResource(R.string.site_edit_title),
            initialDomain = site.domain,
            initialCategory = site.category,
            categories = state.sites.map { it.category }.filter { it.isNotBlank() }.distinct(),
            onSave = { d, c -> vm.edit(site, d, c) },
            onDismiss = { editing = null },
        )
    }
    removing?.let { site ->
        ConfirmDialog(
            title = stringResource(R.string.confirm_remove_title, site.domain),
            text = stringResource(R.string.confirm_remove_desc),
            confirmLabel = stringResource(R.string.block_remove),
            onConfirm = {
                removing = null
                vm.delete(site.id)
            },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun SiteRow(
    site: BlockedWebsiteEntity,
    locked: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            site.domain,
            style = MaterialTheme.typography.titleSmall,
            color = if (site.enabled) La.colors.textPrimary else La.colors.textSecondary,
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
        LaSwitch(site.enabled) { on -> if (on || !locked) onToggle(on) }
    }
}

/** Dialog tambah/ubah situs: domain + kategori. [onSave] mengembalikan false bila domain tidak valid. */
@Composable
private fun SiteDialog(
    title: String,
    initialDomain: String,
    initialCategory: String,
    categories: List<String>,
    onSave: suspend (String, String) -> Boolean,
    onDismiss: () -> Unit,
) {
    var domain by remember { mutableStateOf(initialDomain) }
    var category by remember { mutableStateOf(initialCategory) }
    var invalid by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = La.colors.card,
        titleContentColor = La.colors.textPrimary,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text(stringResource(R.string.site_domain), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                Spacer(Modifier.height(6.dp))
                SearchField(domain, { domain = it; invalid = false }, stringResource(R.string.site_domain_hint), showIcon = false)
                if (invalid) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.site_invalid), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary)
                }
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.site_category), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                Spacer(Modifier.height(6.dp))
                SearchField(category, { category = it.take(30) }, stringResource(R.string.site_category_hint), showIcon = false)
                if (categories.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    ChipScroller(categories.map { it to it }, category) { category = it }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    if (onSave(domain, category)) onDismiss() else invalid = true
                }
            }) {
                Text(stringResource(R.string.btn_save), color = La.colors.textPrimary, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = La.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}
