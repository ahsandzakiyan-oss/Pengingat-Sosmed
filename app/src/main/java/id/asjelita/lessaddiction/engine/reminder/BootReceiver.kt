package id.asjelita.lessaddiction.engine.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.asjelita.lessaddiction.LessAddictionApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Menyalakan kembali layanan setelah HP dinyalakan ulang atau aplikasi diperbarui. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as LessAddictionApp
        CoroutineScope(Dispatchers.Default).launch {
            try {
                ReminderService.sync(context, app.container.settings.current().reminderEnabled)
            } finally {
                pending.finish()
            }
        }
    }
}
