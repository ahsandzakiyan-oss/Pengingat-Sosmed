package id.asjelita.lessaddiction.domain.blocking

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

enum class BlockSource { MANUAL, QUICK, FOCUS, SCHEDULE }

data class SessionSpec(
    val id: Long,
    val kind: String,
    val startedAt: Long,
    val plannedEndAt: Long,
    val strict: Boolean,
    val apps: Set<String>,
    val sites: Set<String> = emptySet(),
    /** Bila tidak null: blokir semua aplikasi kecuali yang ada di sini. */
    val allowOnly: Set<String>? = null,
    val allowlistName: String? = null,
)

data class ScheduleSpec(
    val id: Long,
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    val enabled: Boolean,
    val pausedUntil: Long?,
    val days: Set<Int>,
    val apps: Set<String>,
    val sites: Set<String> = emptySet(),
    val allowlistId: Long? = null,
    val allowOnly: Set<String>? = null,
)

/** Semua masukan yang dibutuhkan untuk menentukan apa yang diblokir. */
data class BlockInputs(
    val manualOn: Boolean = false,
    val blocklist: Set<String> = emptySet(),
    val manualSites: Set<String> = emptySet(),
    val sessions: List<SessionSpec> = emptyList(),
    val schedules: List<ScheduleSpec> = emptyList(),
)

data class RunningSchedule(val spec: ScheduleSpec, val pausedUntil: Long?) {
    val paused: Boolean get() = pausedUntil != null
}

/** Aturan "blokir semua kecuali": aplikasi di [allowed] tetap boleh dibuka. */
data class AllowOnlyRule(val source: BlockSource, val allowed: Set<String>)

/** Keadaan blokir pada satu waktu tertentu. */
data class BlockState(
    val now: Long = 0,
    val blocked: Map<String, BlockSource> = emptyMap(),
    val allowOnly: List<AllowOnlyRule> = emptyList(),
    val blockedSites: Map<String, BlockSource> = emptyMap(),
    val manualOn: Boolean = false,
    val activeSession: SessionSpec? = null,
    val expiredSessions: List<SessionSpec> = emptyList(),
    val running: List<RunningSchedule> = emptyList(),
) {
    /** Mode Ketat terkunci selama sesi ketat berjalan. */
    val strictLocked: Boolean get() = activeSession?.strict == true

    val anyBlocking: Boolean get() = blocked.isNotEmpty() || allowOnly.isNotEmpty() || blockedSites.isNotEmpty()

    /**
     * Sumber blokir untuk aplikasi [pkg], atau null bila boleh dibuka.
     * Aturan "semua kecuali" hanya berlaku untuk aplikasi yang punya ikon di laci aplikasi
     * ([launchable]), sehingga komponen sistem tidak pernah ikut terblokir.
     */
    fun sourceFor(pkg: String, launchable: Set<String>): BlockSource? =
        blocked[pkg] ?: allowOnly.firstOrNull { pkg in launchable && pkg !in it.allowed }?.source

    /** Sumber blokir untuk domain (termasuk subdomain), atau null. */
    fun sourceForDomain(domain: String): BlockSource? {
        if (blockedSites.isEmpty()) return null
        var d = domain.lowercase().trimEnd('.')
        while (true) {
            blockedSites[d]?.let { return it }
            val dot = d.indexOf('.')
            if (dot < 0) return null
            d = d.substring(dot + 1)
        }
    }
}

/**
 * Aturan blokir murni (tanpa Android), supaya mudah diuji:
 *  - sesi Blokir Cepat / fokus yang sedang berjalan,
 *  - jadwal yang sedang dalam jam aktifnya dan tidak dijeda,
 *  - saklar "Blokir sekarang".
 * Jadwal yang melewati tengah malam (mis. 22.00–06.00) dihitung dari hari mulainya.
 */
object BlockPolicy {

    fun evaluate(inputs: BlockInputs, now: Long, zone: ZoneId = ZoneId.systemDefault()): BlockState {
        val blocked = LinkedHashMap<String, BlockSource>()
        val sites = LinkedHashMap<String, BlockSource>()
        val allowOnly = ArrayList<AllowOnlyRule>()

        val active = inputs.sessions
            .filter { now >= it.startedAt && now < it.plannedEndAt }
            .maxByOrNull { it.startedAt }
        val expired = inputs.sessions.filter { now >= it.plannedEndAt }

        active?.let { s ->
            val src = if (s.kind == "FOCUS") BlockSource.FOCUS else BlockSource.QUICK
            s.apps.forEach { blocked.putIfAbsent(it, src) }
            s.sites.forEach { sites.putIfAbsent(normalizeDomain(it), src) }
            s.allowOnly?.let { allowOnly += AllowOnlyRule(src, it) }
        }

        val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone)
        val running = inputs.schedules
            .filter { it.enabled && isInWindow(it, dt) }
            .map { RunningSchedule(it, it.pausedUntil?.takeIf { until -> until > now }) }
        running.filter { !it.paused }.forEach { r ->
            r.spec.apps.forEach { blocked.putIfAbsent(it, BlockSource.SCHEDULE) }
            r.spec.sites.forEach { sites.putIfAbsent(normalizeDomain(it), BlockSource.SCHEDULE) }
            r.spec.allowOnly?.let { allowOnly += AllowOnlyRule(BlockSource.SCHEDULE, it) }
        }

        if (inputs.manualOn) {
            inputs.blocklist.forEach { blocked.putIfAbsent(it, BlockSource.MANUAL) }
            inputs.manualSites.forEach { sites.putIfAbsent(normalizeDomain(it), BlockSource.MANUAL) }
        }

        return BlockState(
            now = now,
            blocked = blocked,
            allowOnly = allowOnly,
            blockedSites = sites,
            manualOn = inputs.manualOn,
            activeSession = active,
            expiredSessions = expired,
            running = running,
        )
    }

    /** Apakah waktu [dt] berada dalam jam aktif jadwal pada hari yang dipilih. */
    fun isInWindow(s: ScheduleSpec, dt: LocalDateTime): Boolean {
        if (s.days.isEmpty()) return false
        val minute = dt.hour * 60 + dt.minute
        val today = dt.dayOfWeek.value
        val yesterday = dt.minusDays(1).dayOfWeek.value
        return when {
            s.startMinute == s.endMinute -> today in s.days // 24 jam penuh
            s.startMinute < s.endMinute -> today in s.days && minute >= s.startMinute && minute < s.endMinute
            else -> (today in s.days && minute >= s.startMinute) || (yesterday in s.days && minute < s.endMinute)
        }
    }

    /**
     * Merapikan masukan domain: "https://www.YouTube.com/watch?v=1" → "youtube.com".
     * Mengembalikan "" bila tidak valid.
     */
    fun normalizeDomain(input: String): String {
        var d = input.trim().lowercase()
        d = d.substringAfter("://")
        d = d.substringBefore('/').substringBefore('?').substringBefore('#')
        d = d.substringAfterLast('@').substringBefore(':')
        d = d.removePrefix("www.").trimEnd('.')
        val valid = d.contains('.') && d.length <= 253 &&
            d.split('.').all { it.isNotEmpty() && it.length <= 63 && it.all { c -> c.isLetterOrDigit() || c == '-' } }
        return if (valid) d else ""
    }
}
