package id.asjelita.lessaddiction.engine.blocking

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.asjelita.lessaddiction.LessAddictionApp
import id.asjelita.lessaddiction.MainActivity
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.ui.components.IconBubble
import id.asjelita.lessaddiction.ui.components.LaButton
import id.asjelita.lessaddiction.ui.components.LaCard
import id.asjelita.lessaddiction.ui.components.StatusPill
import id.asjelita.lessaddiction.ui.theme.La
import id.asjelita.lessaddiction.ui.theme.LessAddictionTheme

/** Layar yang muncul saat aplikasi yang diblokir dibuka. */
class BlockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        val container = (application as LessAddictionApp).container
        val pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        val label = container.usageReader.labelFor(pkg)
        val reason = when (intent.getStringExtra(EXTRA_SOURCE)) {
            "QUICK" -> R.string.blocked_reason_quick
            "FOCUS" -> R.string.blocked_reason_focus
            "SCHEDULE" -> R.string.blocked_reason_schedule
            else -> R.string.blocked_reason_manual
        }

        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val allTasks by container.tasks.all.collectAsStateWithLifecycle(initialValue = emptyList())
            val openTasks = if (settings.showTasksInPopups) allTasks.filter { !it.done } else emptyList()
            var selfMessage by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
            androidx.compose.runtime.LaunchedEffect(Unit) { selfMessage = container.discipline.pickMessage() }
            LessAddictionTheme(settings.themeMode) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(La.colors.background)
                        .systemBarsPadding()
                        .padding(horizontal = 28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    IconBubble(R.drawable.ic_block, size = 76.dp)
                    Spacer(Modifier.height(28.dp))
                    Text(
                        stringResource(R.string.blocked_title, label),
                        style = MaterialTheme.typography.headlineMedium,
                        color = La.colors.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    StatusPill(stringResource(reason), active = false)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        stringResource(R.string.blocked_desc),
                        style = MaterialTheme.typography.bodyLarge,
                        color = La.colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    // Pesan yang ditulis pengguna untuk dirinya sendiri.
                    selfMessage?.let { msg ->
                        Spacer(Modifier.height(22.dp))
                        LaCard {
                            Text(stringResource(R.string.self_msg_from_you), style = MaterialTheme.typography.labelMedium, color = La.colors.textSecondary)
                            Spacer(Modifier.height(8.dp))
                            Text("“$msg”", style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary)
                        }
                    }
                    // Pengingat tugas: alihkan perhatian ke yang masih harus dikerjakan.
                    if (openTasks.isNotEmpty()) {
                        Spacer(Modifier.height(24.dp))
                        LaCard {
                            Text(
                                stringResource(R.string.tasks_still, openTasks.size),
                                style = MaterialTheme.typography.titleSmall,
                                color = La.colors.textPrimary,
                            )
                            openTasks.take(3).forEach { t ->
                                Spacer(Modifier.height(8.dp))
                                Text("○  " + id.asjelita.lessaddiction.data.tasks.TaskRepository.label(t), style = MaterialTheme.typography.bodyLarge, color = La.colors.textPrimary, maxLines = 2)
                            }
                            val more = openTasks.size - 3
                            if (more > 0) {
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(R.string.tasks_more, more), style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        LaButton(
                            stringResource(R.string.tasks_view),
                            onClick = {
                                startActivity(
                                    Intent(this@BlockActivity, MainActivity::class.java)
                                        .putExtra(MainActivity.EXTRA_OPEN, MainActivity.ROUTE_TASKS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                                )
                                finish()
                            },
                            primary = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(if (openTasks.isNotEmpty()) 10.dp else 36.dp))
                    LaButton(stringResource(R.string.blocked_home), onClick = { goHome() }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(18.dp))
                    Text(
                        stringResource(R.string.blocked_emergency_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = La.colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }

    companion object {
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_SOURCE = "source"

        fun show(ctx: Context, pkg: String, source: String) {
            ctx.startActivity(
                Intent(ctx, BlockActivity::class.java)
                    .putExtra(EXTRA_PKG, pkg)
                    .putExtra(EXTRA_SOURCE, source)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
                    ),
            )
        }
    }
}
