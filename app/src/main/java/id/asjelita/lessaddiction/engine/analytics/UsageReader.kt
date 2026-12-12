package id.asjelita.lessaddiction.engine.analytics

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import id.asjelita.lessaddiction.domain.model.AppUsage
import id.asjelita.lessaddiction.domain.model.KnownApps
import id.asjelita.lessaddiction.domain.model.UsageSnapshot
import id.asjelita.lessaddiction.engine.Permissions
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/**
 * Membaca pemakaian hari ini dari UsageStatsManager (izin Akses penggunaan).
 * Semua waktu di sini adalah pemakaian asli perangkat, bukan perkiraan.
 */
class UsageReader(context: Context) {

    private val ctx = context.applicationContext
    private val labelCache = ConcurrentHashMap<String, String>()
    private val launchers: Set<String> by lazy { findLaunchers() }

    fun hasAccess(): Boolean = Permissions.hasUsageAccess(ctx)

    fun readToday(social: Set<String>): UsageSnapshot {
        if (!hasAccess()) return UsageSnapshot()
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return UsageSnapshot()
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(startOfToday(), now) ?: return UsageSnapshot()
        val e = UsageEvents.Event()

        val perApp = HashMap<String, Long>()
        var fg: String? = null
        var fgStart = 0L
        var streakStart = 0L
        var lastSocialEnd = 0L

        fun close(t: Long) {
            val pkg = fg ?: return
            val ms = t - fgStart
            if (ms > 0) perApp[pkg] = (perApp[pkg] ?: 0L) + ms
            if (pkg in social) lastSocialEnd = t
            fg = null
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: continue
            val t = e.timeStamp
            when (e.eventType) {
                RESUMED -> {
                    if (pkg == fg) continue
                    close(t)
                    fg = pkg
                    fgStart = t
                    if (pkg in social && (streakStart == 0L || t - lastSocialEnd > SESSION_GAP_MS)) {
                        streakStart = t
                    }
                }
                PAUSED, STOPPED -> if (pkg == fg) close(t)
                SCREEN_OFF, KEYGUARD_SHOWN, SHUTDOWN -> {
                    close(t)
                    streakStart = 0L // layar mati = sesi selesai
                }
            }
        }

        val current = fg
        var sessionMs = 0L
        var sessionStart = 0L
        if (current != null) {
            perApp[current] = (perApp[current] ?: 0L) + (now - fgStart)
            if (current in social && streakStart > 0) {
                sessionStart = streakStart
                sessionMs = now - streakStart
            }
        }

        val ignored = launchers + setOf("com.android.systemui", ctx.packageName)
        val apps = perApp
            .filter { (pkg, ms) -> ms >= 1_000 && pkg !in ignored }
            .map { (pkg, ms) -> AppUsage(pkg, labelFor(pkg), ms, pkg in social) }
            .sortedByDescending { it.durationMs }

        return UsageSnapshot(
            apps = apps,
            screenTimeMs = apps.sumOf { it.durationMs },
            socialMs = apps.filter { it.isSocial }.sumOf { it.durationMs },
            sessionMs = sessionMs,
            sessionStart = sessionStart,
            currentPackage = current,
        )
    }

    fun labelFor(pkg: String): String = labelCache.getOrPut(pkg) {
        KnownApps.all.firstOrNull { it.packageName == pkg }?.label
            ?: runCatching {
                val pm = ctx.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
    }

    fun isInstalled(pkg: String): Boolean = try {
        ctx.packageManager.getApplicationInfo(pkg, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun findLaunchers(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return ctx.packageManager.queryIntentActivities(home, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
    }

    companion object {
        /** Jeda maksimum antar-aplikasi sosmed yang masih dihitung satu sesi. */
        const val SESSION_GAP_MS = 90_000L

        // Kode jenis event UsageEvents
        private const val RESUMED = 1
        private const val PAUSED = 2
        private const val SCREEN_OFF = 16
        private const val KEYGUARD_SHOWN = 17
        private const val STOPPED = 23
        private const val SHUTDOWN = 26

        fun startOfToday(): Long = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
