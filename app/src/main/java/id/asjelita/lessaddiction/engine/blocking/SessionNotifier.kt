package id.asjelita.lessaddiction.engine.blocking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import id.asjelita.lessaddiction.MainActivity
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.blocking.SessionSpec
import id.asjelita.lessaddiction.engine.Permissions
import id.asjelita.lessaddiction.engine.analytics.Durations
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Notifikasi hitung mundur sesi yang sedang berjalan dan notifikasi saat sesi selesai. */
class SessionNotifier(private val ctx: Context) {

    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private var shownSessionId: Long? = null
    private val doneIds = HashSet<Long>()

    init {
        nm?.createNotificationChannel(
            NotificationChannel(CHANNEL, ctx.getString(R.string.ch_focus), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setShowBadge(false)
            },
        )
    }

    fun update(active: SessionSpec?) {
        val manager = nm ?: return
        if (active == null) {
            if (shownSessionId != null) manager.cancel(ID_RUNNING)
            shownSessionId = null
            return
        }
        if (active.id == shownSessionId || !Permissions.hasNotifications(ctx)) return
        shownSessionId = active.id
        val title = ctx.getString(R.string.notif_session_running, ctx.getString(kindLabel(active.kind)))
        val text = ctx.getString(R.string.notif_session_running_text, active.apps.size, timeOf(active.plannedEndAt))
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(active.plannedEndAt)
            .setShowWhen(true)
            .setContentIntent(openApp())
            .build()
        manager.notify(ID_RUNNING, n)
    }

    fun sessionDone(s: SessionSpec) {
        val manager = nm ?: return
        if (!doneIds.add(s.id)) return
        manager.cancel(ID_RUNNING)
        shownSessionId = null
        if (!Permissions.hasNotifications(ctx)) return
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(ctx.getString(R.string.notif_session_done_title))
            .setContentText(ctx.getString(R.string.notif_session_done_text, Durations.format(ctx.resources, s.plannedEndAt - s.startedAt)))
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()
        manager.notify(ID_DONE, n)
    }

    private fun timeOf(ms: Long): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(ctx.resources.configuration.locales[0])
            .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        ctx, 1,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val CHANNEL = "focus"
        private const val ID_RUNNING = 10
        private const val ID_DONE = 11

        fun kindLabel(kind: String): Int = if (kind == "FOCUS") R.string.focus_title else R.string.quick_title
    }
}
