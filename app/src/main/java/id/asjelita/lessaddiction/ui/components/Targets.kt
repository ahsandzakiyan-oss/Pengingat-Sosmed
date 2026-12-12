package id.asjelita.lessaddiction.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.data.db.AllowlistWithApps
import id.asjelita.lessaddiction.data.db.BlockedWebsiteEntity
import id.asjelita.lessaddiction.ui.theme.La

/**
 * Pilihan "yang diblokir": aplikasi terpilih, atau semua kecuali daftar diizinkan.
 * Dipakai di Blokir Cepat / sesi fokus dan di editor jadwal.
 */
@Composable
fun BlockModeCard(
    allowOnly: Boolean,
    onMode: (Boolean) -> Unit,
    allowlists: List<AllowlistWithApps>,
    allowlistId: Long?,
    onAllowlist: (Long) -> Unit,
) {
    LaCard {
        Text(stringResource(R.string.mode_label), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
        Spacer(Modifier.height(10.dp))
        ChoiceRow(
            options = listOf(false to stringResource(R.string.mode_selected), true to stringResource(R.string.mode_all_except)),
            selected = allowOnly,
            onSelect = onMode,
        )
        if (allowOnly) {
            Spacer(Modifier.height(14.dp))
            if (allowlists.isEmpty()) {
                Text(stringResource(R.string.mode_no_lists), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary)
            } else {
                Text(stringResource(R.string.mode_pick_list), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                Spacer(Modifier.height(8.dp))
                ChipScroller(
                    allowlists.map { it.list.id to it.list.name },
                    allowlistId ?: -1L,
                    onAllowlist,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.mode_all_except_note), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
        }
    }
}

/** Daftar situs tersimpan yang bisa dicentang untuk sesi atau jadwal. */
@Composable
fun SiteChecklist(
    sites: List<BlockedWebsiteEntity>,
    selected: Set<String>,
    filterOn: Boolean,
    onToggle: (String) -> Unit,
) {
    LaCard(padding = 14.dp) {
        if (sites.isEmpty()) {
            Text(stringResource(R.string.sites_none_saved), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            return@LaCard
        }
        if (!filterOn) {
            Text(stringResource(R.string.sites_need_filter), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary)
            Spacer(Modifier.height(8.dp))
        }
        Column {
            sites.forEachIndexed { i, site ->
                if (i > 0) Divider()
                SiteCheckRow(site.domain, site.category, site.domain in selected) { onToggle(site.domain) }
            }
        }
    }
}

@Composable
private fun SiteCheckRow(domain: String, category: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(domain, style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
            if (category.isNotBlank()) {
                Text(category, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
            }
        }
        CheckCircle(checked)
    }
}
