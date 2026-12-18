package id.asjelita.lessaddiction.engine.reminder

import id.asjelita.lessaddiction.data.tasks.TaskRepository
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import id.asjelita.lessaddiction.LessAddictionApp
import id.asjelita.lessaddiction.MainActivity
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.engine.Permissions
import id.asjelita.lessaddiction.engine.analytics.Durations
import id.asjelita.lessaddiction.engine.analytics.UsageReader
import id.asjelita.lessaddiction.domain.usage.UsageAccumulator
import id.asjelita.lessaddiction.engine.widget.UsageWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Layanan latar depan pengingat sosmed (dibawa dari Pengingat Sosmed).
 * Tiap 30 detik saat layar menyala: hitung pemakaian sosmed, perbarui notifikasi,
 * dan kirim pengingat bila sesi nonstop atau batas harian terlewati.
 */
class ReminderService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null

    private lateinit var overlay: ReminderOverlay
    private var acc: UsageAccumulator? = null
    private var lastWidget = 0L

    override fun onCreate() {
        super.onCreate()
        createChannels(this)
        overlay = ReminderOverlay(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = statusNotification(getString(R.string.notif_starting), null)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_STATUS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID_STATUS, n)
        }
        if (loop?.isActive != true) {
            loop = scope.launch {
                while (isActive) {
                    runCatching { check() }
                    delay(TICK_MS)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        overlay.dismiss()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun check() {
        val container = (application as LessAddictionApp).container
        val settings = container.settings.current()
        if (!settings.reminderEnabled) {
            stopSelf()
            return
        }
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (!Permissions.hasUsageAccess(this)) {
            nm.notify(ID_STATUS, statusNotification(getString(R.string.notif_no_perm), getString(R.string.notif_no_perm_desc)))
            return
        }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return // layar mati: hemat baterai

        // Baca hanya event baru sejak pemeriksaan sebelumnya (hemat baterai); mulai ulang tiap hari baru.
        val dayStart = UsageReader.startOfToday()
        val reader = container.usageReader
        val a = acc?.takeIf { it.begin == dayStart && it.social == settings.socialApps }
            ?: UsageAccumulator(settings.socialApps, dayStart).also { acc = it }
        val now = System.currentTimeMillis()
        reader.feed(a, now)
        val snap = reader.toSnapshot(a, now)

        // Widget diperbarui paling sering tiap 5 menit.
        if (now - lastWidget > 5 * 60_000L) {
            lastWidget = now
            UsageWidgetProvider.refreshAll(this)
        }

        // Tutup overlay bila pengguna sudah meninggalkan aplikasi sosmed.
        if (overlay.isShowing && (snap.currentPackage == null || snap.currentPackage !in settings.socialApps)) {
            withContext(Dispatchers.Main) { overlay.dismiss() }
        }

        val intervalMs = settings.reminderIntervalMin * 60_000L
        val limitMs = settings.dailyLimitMin * 60_000L
        val fmt = { ms: Long -> Durations.format(resources, ms) }

        val title = getString(R.string.notif_status_title, fmt(snap.socialMs))
        val text = if (snap.sessionMs > 0 && snap.currentPackage != null) {
            getString(R.string.notif_session, fmt(snap.sessionMs), container.usageReader.labelFor(snap.currentPackage))
        } else {
            getString(R.string.notif_limit, fmt(limitMs))
        }
        nm.notify(ID_STATUS, statusNotification(title, text))

        val state = getSharedPreferences(STATE, MODE_PRIVATE)

        // 1) Sesi sosmed nonstop
        if (snap.sessionMs > 0) {
            val step = (snap.sessionMs / intervalMs).toInt()
            val last = if (state.getLong("sessStart", 0) == snap.sessionStart) state.getInt("sessStep", 0) else 0
            if (step >= 1 && step > last) {
                state.edit().putLong("sessStart", snap.sessionStart).putInt("sessStep", step).apply()
                val pkg = snap.currentPackage.orEmpty()
                val label = container.usageReader.labelFor(pkg)
                remind(
                    nm = nm,
                    useOverlay = settings.reminderOverlay,
                    pkg = pkg,
                    title = getString(R.string.overlay_passed, fmt(step * intervalMs)),
                    subtitle = getString(R.string.overlay_on_app, label),
                    message = awarenessMessage(step),
                    meta = getString(R.string.overlay_today_total, fmt(snap.socialMs)),
                    notifTitle = getString(R.string.alert_session_title, fmt(step * intervalMs)),
                    notifText = getString(R.string.alert_session_text, fmt(snap.socialMs)),
                )
                return
            }
        }

        // 2) Batas harian, lalu diulang tiap interval setelah terlewati
        if (snap.socialMs >= limitMs && snap.sessionMs > 0) {
            val day = UsageReader.startOfToday()
            val step = 1 + ((snap.socialMs - limitMs) / intervalMs).toInt()
            val last = if (state.getLong("dayKey", 0) == day) state.getInt("dayStep", 0) else 0
            if (step > last) {
                state.edit().putLong("dayKey", day).putInt("dayStep", step).apply()
                val pkg = snap.currentPackage.orEmpty()
                remind(
                    nm = nm,
                    useOverlay = settings.reminderOverlay,
                    pkg = pkg,
                    title = getString(R.string.alert_limit_title),
                    subtitle = getString(R.string.overlay_on_app, container.usageReader.labelFor(pkg)),
                    message = getString(R.string.alert_limit_text, fmt(snap.socialMs), fmt(limitMs)),
                    meta = getString(R.string.overlay_today_total, fmt(snap.socialMs)),
                    notifTitle = getString(R.string.alert_limit_title),
                    notifText = getString(R.string.alert_limit_text, fmt(snap.socialMs), fmt(limitMs)),
                )
            }
        }
    }

    /** Overlay di atas aplikasi bila diizinkan; bila tidak, notifikasi biasa (cadangan). */
    private suspend fun remind(
        nm: NotificationManager,
        useOverlay: Boolean,
        pkg: String,
        title: String,
        subtitle: String,
        message: String,
        meta: String,
        notifTitle: String,
        notifText: String,
    ) {
        // Tugas yang masih terbuka ikut ditampilkan, supaya teringat masih ada pekerjaan.
        val c = (application as LessAddictionApp).container
        val open = if (c.settings.current().showTasksInPopups) runCatching { c.tasks.open() }.getOrDefault(emptyList()) else emptyList()
        val selfMessage = c.discipline.pickMessage()
        val shown = useOverlay && withContext(Dispatchers.Main) {
            overlay.show(pkg, title, subtitle, message, meta, open.take(3).map { TaskRepository.label(it) }, open.size, selfMessage)
        }
        if (!shown) {
            var text = notifText
            if (selfMessage != null) text += " “$selfMessage”"
            if (open.isNotEmpty()) text += " " + getString(R.string.tasks_still, open.size) + " " + open.take(3).joinToString(" · ") { TaskRepository.label(it) }
            alert(nm, notifTitle, text)
        }
    }

    private fun awarenessMessage(step: Int): String = getString(
        when (step % 4) {
            1 -> R.string.reminder_msg_1
            2 -> R.string.reminder_msg_2
            3 -> R.string.reminder_msg_3
            else -> R.string.reminder_msg_4
        },
    )

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun statusNotification(title: String, text: String?): Notification {
        val b = Notification.Builder(this, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openApp())
        if (text != null) b.setContentText(text)
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return b.build()
    }

    private fun alert(nm: NotificationManager, title: String, text: String) {
        val n = Notification.Builder(this, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(openApp())
            .build()
        nm.notify(ID_ALERT, n)
    }

    companion object {
        private const val CH_STATUS = "status"
        private const val CH_ALERT = "reminder"
        private const val ID_STATUS = 1
        private const val ID_ALERT = 2
        private const val TICK_MS = 20_000L
        private const val STATE = "reminder_state"

        fun createChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            val status = NotificationChannel(CH_STATUS, ctx.getString(R.string.ch_status), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
            val alert = NotificationChannel(CH_ALERT, ctx.getString(R.string.ch_alert), NotificationManager.IMPORTANCE_HIGH)
                .apply {
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400)
                }
            nm.createNotificationChannel(status)
            nm.createNotificationChannel(alert)
        }

        /** Menyalakan atau mematikan layanan sesuai pengaturan dan izin. */
        fun sync(ctx: Context, enabled: Boolean) {
            val intent = Intent(ctx, ReminderService::class.java)
            if (enabled && Permissions.hasUsageAccess(ctx)) {
                runCatching { ctx.startForegroundService(intent) }
            } else {
                ctx.stopService(intent)
            }
        }
    }
}
