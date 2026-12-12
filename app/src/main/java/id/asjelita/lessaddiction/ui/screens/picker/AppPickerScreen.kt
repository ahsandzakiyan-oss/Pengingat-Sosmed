package id.asjelita.lessaddiction.ui.screens.picker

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.ui.components.AppIcon
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.SearchField
import id.asjelita.lessaddiction.ui.theme.La

@Composable
fun AppPickerScreen(onClose: () -> Unit, vm: AppPickerViewModel = viewModel(factory = AppPickerViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_back),
                contentDescription = stringResource(R.string.btn_back),
                tint = La.colors.textPrimary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(12.dp)
                    .size(22.dp),
            )
            Text(stringResource(R.string.picker_title), style = MaterialTheme.typography.headlineSmall, color = La.colors.textPrimary)
        }
        Box(Modifier.padding(horizontal = 20.dp)) {
            SearchField(state.query, vm::setQuery, stringResource(R.string.picker_search))
        }
        Spacer(Modifier.height(8.dp))

        Box(Modifier.weight(1f)) {
            when {
                state.loading -> CenterText(stringResource(R.string.picker_loading))
                state.apps.isEmpty() && state.query.isNotBlank() -> CenterText(stringResource(R.string.picker_empty, state.query))
                else -> LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                    items(state.apps, key = { it.packageName }) { app ->
                        val blocked = app.packageName in state.alreadyBlocked
                        val checked = blocked || app.packageName in state.selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !blocked, role = Role.Checkbox) { vm.toggle(app.packageName) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(app.packageName, size = 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    app.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = La.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (blocked) {
                                    Text(stringResource(R.string.picker_already), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                                }
                            }
                            CheckMark(checked = checked, dimmed = blocked)
                        }
                    }
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .background(La.colors.background)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            LaButton(
                stringResource(R.string.picker_save, state.selected.size),
                onClick = { if (state.selected.isNotEmpty()) vm.save(onClose) else onClose() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CenterText(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = La.colors.textSecondary)
    }
}

@Composable
private fun CheckMark(checked: Boolean, dimmed: Boolean) {
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (checked) (if (dimmed) La.colors.textSecondary else La.colors.accent) else La.colors.background)
            .border(1.5.dp, if (checked) La.colors.accent.copy(alpha = 0f) else La.colors.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = La.colors.onAccent, modifier = Modifier.size(16.dp))
        }
    }
}
