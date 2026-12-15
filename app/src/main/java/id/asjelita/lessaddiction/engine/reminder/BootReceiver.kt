package id.asjelita.lessaddiction.engine.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.asjelita.lessaddiction.LessAddictionApp
import id.asjelita.lessaddiction.engine.vpn.DnsVpnService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Menyalakan kembali layanan setelah HP dinyalakan ulang atau aplikasi diperbarui. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val app = context.applicationContext as LessAddictionApp
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val s = app.container.settings.current()
                ReminderService.sync(context, s.reminderEnabled)
                DnsVpnService.sync(context, s.siteBlockingEnabled)
                id.asjelita.lessaddiction.engine.discipline.PlanReminderReceiver.schedule(context, s.planReminderEnabled, s.planReminderMinute)
            } finally {
                pending.finish()
            }
        }
    }
}
