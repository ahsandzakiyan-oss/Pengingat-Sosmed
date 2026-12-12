package id.asjelita.lessaddiction.engine.analytics

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import id.asjelita.lessaddiction.domain.model.AppUsage
import id.asjelita.lessaddiction.domain.model.KnownApps
import id.asjelita.lessaddiction.domain.model.UsageSnapshot
import id.asjelita.lessaddiction.domain.usage.RawEvent
import id.asjelita.lessaddiction.domain.usage.UsageAccumulator
import id.asjelita.lessaddiction.engine.Permissions
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * Membaca pemakaian dari UsageStatsManager (izin Akses penggunaan).
 * Semua waktu di sini adalah pemakaian asli perangkat, bukan perkiraan.
 */
class UsageReader(context: Context) {

    private val ctx = context.applicationContext
    private val labelCache = ConcurrentHashMap<String, String>()
    private val launchers: Set<String> by lazy { findLaunchers() }

    fun hasAccess(): Boolean = Permissions.hasUsageAccess(ctx)

    fun readToday(social: Set<String>): UsageSnapshot = read(startOfToday(), System.currentTimeMillis(), social)

    /** Pemakaian dalam rentang [begin, end). */
    fun read(begin: Long, end: Long, social: Set<String>): UsageSnapshot {
        if (!hasAccess()) return UsageSnapshot()
        val acc = UsageAccumulator(social, begin)
        feed(acc, end)
        return toSnapshot(acc, end)
    }

    /** Mengumpankan event baru sejak [UsageAccumulator.readUntil] sampai [until]. */
    fun feed(acc: UsageAccumulator, until: Long) {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        if (until <= acc.readUntil) return
        val events = usm.queryEvents(acc.readUntil, until) ?: return
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: continue
            acc.feed(RawEvent(e.eventType, pkg, e.timeStamp))
        }
        acc.readUntil = until
    }

    fun toSnapshot(acc: UsageAccumulator, now: Long): UsageSnapshot {
        val a = acc.snapshot(now)
        val ignored = launchers + setOf("com.android.systemui", ctx.packageName)
        val apps = a.perApp
            .filter { (pkg, ms) -> ms >= 1_000 && pkg !in ignored }
            .map { (pkg, ms) -> AppUsage(pkg, labelFor(pkg), ms, isSocial = pkg in acc.social) }
            .sortedByDescending { it.durationMs }
        return UsageSnapshot(
            apps = apps,
            screenTimeMs = apps.sumOf { it.durationMs },
            socialMs = apps.filter { it.isSocial }.sumOf { it.durationMs },
            sessionMs = a.sessionMs,
            sessionStart = a.sessionStart,
            currentPackage = a.current,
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
        fun startOfToday(): Long = startOfDay(LocalDate.now())

        fun startOfDay(date: LocalDate): Long =
            date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}

/** Menandai aplikasi sosmed dan menghitung total sosmed. */
fun UsageSnapshot.markSocial(social: Set<String>): UsageSnapshot {
    val marked = apps.map { it.copy(isSocial = it.packageName in social) }
    return copy(apps = marked, socialMs = marked.filter { it.isSocial }.sumOf { it.durationMs })
}
