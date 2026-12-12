package id.asjelita.lessaddiction.ui.screens.schedule

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.ui.components.Divider
import id.asjelita.lessaddiction.ui.components.EmptyState
import id.asjelita.lessaddiction.ui.components.FeatureRow
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.PhaseBadge
import id.asjelita.lessaddiction.ui.components.ScreenHeader

@Composable
fun ScheduleScreen() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        ScreenHeader(stringResource(R.string.schedule_title), stringResource(R.string.schedule_subtitle))
        EmptyState(
            icon = R.drawable.ic_schedule,
            title = stringResource(R.string.schedule_empty_title),
            description = stringResource(R.string.schedule_empty_desc),
        ) {
            LaButton(stringResource(R.string.btn_new_schedule), onClick = {}, icon = R.drawable.ic_plus, phase = 3)
        }
        Spacer(Modifier.height(14.dp))
        LaCard(padding = 8.dp) {
            Column(Modifier.padding(horizontal = 10.dp)) {
                FeatureRow(
                    icon = R.drawable.ic_lock,
                    title = stringResource(R.string.strict_title),
                    description = stringResource(R.string.strict_desc),
                ) { PhaseBadge(3) }
                Divider()
                FeatureRow(
                    icon = R.drawable.ic_pause,
                    title = stringResource(R.string.pause_title),
                    description = stringResource(R.string.pause_desc),
                ) { PhaseBadge(3) }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}
