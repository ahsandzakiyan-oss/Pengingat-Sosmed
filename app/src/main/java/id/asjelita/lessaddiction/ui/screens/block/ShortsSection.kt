package id.asjelita.lessaddiction.ui.screens.block

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.shorts.ShortPlatform
import id.asjelita.lessaddiction.engine.blocking.BlockAccessibilityService
import id.asjelita.lessaddiction.ui.common.app
import id.asjelita.lessaddiction.ui.components.AccessibilityDisclosureDialog
import id.asjelita.lessaddiction.ui.components.AppIcon
import id.asjelita.lessaddiction.ui.components.ConfirmDialog
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.LaSwitch
import id.asjelita.lessaddiction.ui.theme.La
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ShortsUiState(
    val enabled: Set<ShortPlatform> = emptySet(),
    val accessibilityOn: Boolean = true,
    val locked: Boolean = false,
)

class ShortsViewModel(private val app: android.app.Application, private val c: AppContainer) : ViewModel() {
    private val a11y = MutableStateFlow(BlockAccessibilityService.isEnabled(app))

    val state: StateFlow<ShortsUiState> = combine(c.settings.settings, a11y, c.blockingState.state(5_000)) { s, on, b ->
        ShortsUiState(ShortPlatform.parse(s.shortBlock), on, b.strictLocked)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShortsUiState())

    fun refresh() {
        a11y.value = BlockAccessibilityService.isEnabled(app)
    }

    /** Saat Mode Ketat aktif, Short blocker hanya bisa dinyalakan, tidak bisa dimatikan. */
    fun set(p: ShortPlatform, on: Boolean) = viewModelScope.launch {
        if (on || !state.value.locked) c.settings.setShortPlatform(p.name, on)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val a = app()
                ShortsViewModel(a, a.container)
            }
        }
    }
}

/** Isi tab "Shorts" di layar Blokir. */
@Composable
fun ShortsSection(vm: ShortsViewModel = viewModel(factory = ShortsViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var consentFor by remember { mutableStateOf<ShortPlatform?>(null) }
    var a11yDisclosure by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    LaCard {
        Text(stringResource(R.string.shorts_title), style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.shorts_desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
        if (state.enabled.isNotEmpty() && !state.accessibilityOn) {
            Spacer(Modifier.height(14.dp))
            Divider()
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.block_needs_a11y), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary)
            Spacer(Modifier.height(12.dp))
            LaButton(stringResource(R.string.btn_enable_a11y), onClick = { a11yDisclosure = true }, modifier = Modifier.fillMaxWidth())
        }
    }
    Spacer(Modifier.height(14.dp))
    LaCard(padding = 14.dp) {
        ShortPlatform.entries.forEachIndexed { i, p ->
            if (i > 0) Divider()
            val desc = when (p) {
                ShortPlatform.YOUTUBE -> R.string.shorts_youtube_desc
                ShortPlatform.INSTAGRAM -> R.string.shorts_instagram_desc
                ShortPlatform.TIKTOK -> R.string.shorts_tiktok_desc
            }
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(p.packages.first(), size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.label, style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
                    Text(stringResource(desc), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                }
                Spacer(Modifier.width(10.dp))
                val on = p in state.enabled
                LaSwitch(on) { want ->
                    when {
                        want && state.enabled.isEmpty() -> {
                            consentFor = p // persetujuan pertama kali
                        }
                        want -> {
                            vm.set(p, true)
                        }
                        !state.locked -> {
                            vm.set(p, false)
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    if (state.locked) {
        Text(stringResource(R.string.locked_short), style = MaterialTheme.typography.bodyMedium, color = La.colors.textPrimary, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(8.dp))
    }
    Text(stringResource(R.string.shorts_note), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary, modifier = Modifier.padding(horizontal = 4.dp))

    consentFor?.let { p ->
        ConfirmDialog(
            title = stringResource(R.string.shorts_disclosure_title),
            text = stringResource(R.string.shorts_disclosure_body),
            confirmLabel = stringResource(R.string.btn_turn_on),
            onConfirm = {
                consentFor = null
                vm.set(p, true)
                if (!state.accessibilityOn) a11yDisclosure = true
            },
            onDismiss = { consentFor = null },
        )
    }
    if (a11yDisclosure) {
        AccessibilityDisclosureDialog(
            onAgree = {
                a11yDisclosure = false
                BlockAccessibilityService.openSettings(ctx)
            },
            onDismiss = { a11yDisclosure = false },
        )
    }
}
