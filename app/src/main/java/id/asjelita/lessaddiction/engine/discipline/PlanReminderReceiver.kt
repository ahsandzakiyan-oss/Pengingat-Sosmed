package id.asjelita.lessaddiction.engine.discipline

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.asjelita.lessaddiction.LessAddictionApp
import id.asjelita.lessaddiction.MainActivity
import id.asjelita.lessaddiction.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Notifikasi malam: refleksi hari ini dan tulis rencana besok.
 * Memakai alarm biasa (tidak tepat ke detik, hemat baterai, tanpa izin alarm tepat waktu).
 */
class PlanReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val pending = goAsync()
        val app = context.applicationContext as LessAddictionApp
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val s = app.container.settings.current()
                if (s.planReminderEnabled) {
                    notify(context)
                    schedule(context, true, s.planReminderMinute)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION = "id.asjelita.lessaddiction.PLAN_REMINDER"
        private const val CHANNEL = "discipline"
        private const val NOTIF_ID = 30

        /** Pasang (atau batalkan) alarm berikutnya pada jam [minute]. */
        fun schedule(ctx: Context, enabled: Boolean, minute: Int) {
            val am = ctx.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(
                ctx, 41,
                Intent(ctx, PlanReminderReceiver::class.java).setAction(ACTION),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            if (!enabled) {
                am.cancel(pi)
                return
            }
            val now = LocalDateTime.now()
            var at = LocalDate.now().atTime(minute / 60, minute % 60)
            if (!at.isAfter(now.plusSeconds(30))) at = at.plusDays(1)
            val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi) }
        }

        fun createChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, ctx.getString(R.string.ch_discipline), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }

        private fun notify(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            createChannel(ctx)
            val open = PendingIntent.getActivity(
                ctx, 42,
                Intent(ctx, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_OPEN, MainActivity.ROUTE_DISCIPLINE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val text = ctx.getString(R.string.plan_notif_text)
            val n = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(ctx.getString(R.string.plan_notif_title))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(open)
                .build()
            runCatching { nm.notify(NOTIF_ID, n) }
        }
    }
}
