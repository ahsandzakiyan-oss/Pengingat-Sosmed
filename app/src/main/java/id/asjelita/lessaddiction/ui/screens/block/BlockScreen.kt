package id.asjelita.lessaddiction.ui.screens.block

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.ui.components.ChoiceRow
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.FeatureRow
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.PhaseBadge
import id.asjelita.lessaddiction.ui.components.ScreenHeader

private enum class BlockTab { APPS, WEBSITES }

@Composable
fun BlockScreen() {
    var tab by rememberSaveable { mutableStateOf(BlockTab.APPS) }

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

        when (tab) {
            BlockTab.APPS -> {
                EmptyState(
                    icon = R.drawable.ic_apps,
                    title = stringResource(R.string.block_apps_empty_title),
                    description = stringResource(R.string.block_apps_empty_desc),
                ) {
                    LaButton(stringResource(R.string.btn_add_apps), onClick = {}, icon = R.drawable.ic_plus, phase = 2)
                }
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
}
