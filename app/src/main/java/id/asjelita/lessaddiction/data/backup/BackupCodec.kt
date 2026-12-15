package id.asjelita.lessaddiction.data.backup

import id.asjelita.lessaddiction.domain.blocking.BlockPolicy
import org.json.JSONArray
import org.json.JSONObject

data class BackupSettings(
    val theme: String,
    val reminderEnabled: Boolean,
    val reminderIntervalMin: Int,
    val dailyLimitMin: Int,
    val socialApps: Set<String>,
    val reminderOverlay: Boolean,
    val shortBlock: Set<String> = emptySet(),
    val intentionEnabled: Boolean = false,
    val intentionPauseSec: Int = 10,
    val planReminderEnabled: Boolean = false,
    val planReminderMinute: Int = 21 * 60,
)

data class BackupApp(val packageName: String, val label: String, val enabled: Boolean)
data class BackupSite(val domain: String, val category: String, val enabled: Boolean)
data class BackupAllowlist(val name: String, val apps: Set<String>)
data class BackupSchedule(
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    val enabled: Boolean,
    val days: Set<Int>,
    val apps: Set<String>,
    val sites: Set<String>,
    val allowlistName: String?,
)

data class BackupTask(val text: String, val done: Boolean)

data class BackupData(
    val createdAt: Long,
    val appVersion: String,
    val settings: BackupSettings,
    val apps: List<BackupApp>,
    val sites: List<BackupSite>,
    val allowlists: List<BackupAllowlist>,
    val schedules: List<BackupSchedule>,
    val tasks: List<BackupTask> = emptyList(),
    /** Nama kebiasaan di Rutinitas harian (tanpa riwayat centang). */
    val habits: List<String> = emptyList(),
    /** Pesan untuk diri sendiri. */
    val selfMessages: List<String> = emptyList(),
)

/**
 * Format cadangan LessAddiction (JSON, berversi).
 * Saat membaca, struktur diperiksa ketat; entri yang tidak valid dilewati,
 * dan file yang bukan cadangan LessAddiction ditolak seluruhnya.
 * Tidak menyimpan riwayat pemakaian, sesi fokus, atau data pribadi lain.
 */
object BackupCodec {
    const val FORMAT = "lessaddiction-backup"
    const val VERSION = 1
    const val MAX_BYTES = 1_000_000
    private const val MAX_ITEMS = 1_000
    private val PACKAGE = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val THEMES = setOf("DARK", "LIGHT", "SYSTEM")
    private val SHORT_NAMES = setOf("YOUTUBE", "INSTAGRAM", "TIKTOK")

    fun encode(d: BackupData): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("createdAt", d.createdAt)
        put("appVersion", d.appVersion)
        put("settings", JSONObject().apply {
            put("theme", d.settings.theme)
            put("reminderEnabled", d.settings.reminderEnabled)
            put("reminderIntervalMin", d.settings.reminderIntervalMin)
            put("dailyLimitMin", d.settings.dailyLimitMin)
            put("socialApps", JSONArray(d.settings.socialApps.sorted()))
            put("reminderOverlay", d.settings.reminderOverlay)
            put("shortBlock", JSONArray(d.settings.shortBlock.sorted()))
            put("intentionEnabled", d.settings.intentionEnabled)
            put("intentionPauseSec", d.settings.intentionPauseSec)
            put("planReminderEnabled", d.settings.planReminderEnabled)
            put("planReminderMinute", d.settings.planReminderMinute)
        })
        put("blockedApps", JSONArray(d.apps.map {
            JSONObject().put("packageName", it.packageName).put("label", it.label).put("enabled", it.enabled)
        }))
        put("websites", JSONArray(d.sites.map {
            JSONObject().put("domain", it.domain).put("category", it.category).put("enabled", it.enabled)
        }))
        put("allowlists", JSONArray(d.allowlists.map {
            JSONObject().put("name", it.name).put("apps", JSONArray(it.apps.sorted()))
        }))
        put("tasks", JSONArray(d.tasks.map { JSONObject().put("text", it.text).put("done", it.done) }))
        put("habits", JSONArray(d.habits))
        put("selfMessages", JSONArray(d.selfMessages))
        put("schedules", JSONArray(d.schedules.map { s ->
            JSONObject().apply {
                put("name", s.name)
                put("startMinute", s.startMinute)
                put("endMinute", s.endMinute)
                put("enabled", s.enabled)
                put("days", JSONArray(s.days.sorted()))
                put("apps", JSONArray(s.apps.sorted()))
                put("sites", JSONArray(s.sites.sorted()))
                if (s.allowlistName != null) put("allowlist", s.allowlistName)
            }
        }))
    }.toString(2)

    /** Null bila teks bukan cadangan LessAddiction yang valid. */
    fun decode(text: String): BackupData? = runCatching {
        if (text.length > MAX_BYTES) return null
        val o = JSONObject(text)
        if (o.optString("format") != FORMAT) return null
        val version = o.optInt("version", -1)
        if (version < 1 || version > VERSION) return null
        val st = o.getJSONObject("settings")

        val settings = BackupSettings(
            theme = st.optString("theme", "DARK").takeIf { it in THEMES } ?: "DARK",
            reminderEnabled = st.optBoolean("reminderEnabled", false),
            reminderIntervalMin = st.optInt("reminderIntervalMin", 15).coerceIn(1, 240),
            dailyLimitMin = st.optInt("dailyLimitMin", 60).coerceIn(5, 1440),
            socialApps = packages(st.optJSONArray("socialApps")),
            reminderOverlay = st.optBoolean("reminderOverlay", true),
            shortBlock = strings(st.optJSONArray("shortBlock")).filter { it in SHORT_NAMES }.toSet(),
            intentionEnabled = st.optBoolean("intentionEnabled", false),
            intentionPauseSec = st.optInt("intentionPauseSec", 10).coerceIn(3, 60),
            planReminderEnabled = st.optBoolean("planReminderEnabled", false),
            planReminderMinute = st.optInt("planReminderMinute", 21 * 60).coerceIn(0, 1439),
        )
        val apps = objects(o.optJSONArray("blockedApps")).mapNotNull { a ->
            val pkg = a.optString("packageName")
            if (!PACKAGE.matches(pkg)) null
            else BackupApp(pkg, a.optString("label", pkg).take(100), a.optBoolean("enabled", true))
        }.distinctBy { it.packageName }
        val sites = objects(o.optJSONArray("websites")).mapNotNull { w ->
            val d = BlockPolicy.normalizeDomain(w.optString("domain"))
            if (d.isEmpty()) null else BackupSite(d, w.optString("category", "").take(30), w.optBoolean("enabled", true))
        }.distinctBy { it.domain }
        val lists = objects(o.optJSONArray("allowlists")).mapNotNull { l ->
            val name = l.optString("name").trim().take(40)
            if (name.isEmpty()) null else BackupAllowlist(name, packages(l.optJSONArray("apps")))
        }.distinctBy { it.name }
        val schedules = objects(o.optJSONArray("schedules")).mapNotNull { s ->
            val name = s.optString("name").trim().take(40)
            val start = s.optInt("startMinute", -1)
            val end = s.optInt("endMinute", -1)
            val days = ints(s.optJSONArray("days")).filter { it in 1..7 }.toSet()
            if (name.isEmpty() || start !in 0..1439 || end !in 0..1439 || days.isEmpty()) {
                null
            } else {
                BackupSchedule(
                    name = name,
                    startMinute = start,
                    endMinute = end,
                    enabled = s.optBoolean("enabled", true),
                    days = days,
                    apps = packages(s.optJSONArray("apps")),
                    sites = strings(s.optJSONArray("sites")).map { BlockPolicy.normalizeDomain(it) }.filter { it.isNotEmpty() }.toSet(),
                    allowlistName = s.optString("allowlist", "").trim().takeIf { it.isNotEmpty() && lists.any { l -> l.name == it } },
                )
            }
        }
        val tasks = objects(o.optJSONArray("tasks")).mapNotNull { t ->
            val text = t.optString("text").trim().take(120)
            if (text.isEmpty()) null else BackupTask(text, t.optBoolean("done", false))
        }
        val habits = strings(o.optJSONArray("habits")).map { it.trim().take(60) }.filter { it.isNotEmpty() }.distinct().take(12)
        val messages = strings(o.optJSONArray("selfMessages")).map { it.trim().take(140) }.filter { it.isNotEmpty() }.distinct().take(10)
        BackupData(
            tasks = tasks,
            habits = habits,
            selfMessages = messages,
            createdAt = o.optLong("createdAt", 0),
            appVersion = o.optString("appVersion", "").take(30),
            settings = settings,
            apps = apps,
            sites = sites,
            allowlists = lists,
            schedules = schedules,
        )
    }.getOrNull()

    private fun objects(a: JSONArray?): List<JSONObject> =
        if (a == null) emptyList() else (0 until minOf(a.length(), MAX_ITEMS)).mapNotNull { a.optJSONObject(it) }

    private fun strings(a: JSONArray?): List<String> =
        if (a == null) emptyList() else (0 until minOf(a.length(), MAX_ITEMS)).mapNotNull { a.opt(it) as? String }

    private fun ints(a: JSONArray?): List<Int> =
        if (a == null) emptyList() else (0 until minOf(a.length(), MAX_ITEMS)).mapNotNull { (a.opt(it) as? Number)?.toInt() }

    private fun packages(a: JSONArray?): Set<String> = strings(a).filter { PACKAGE.matches(it) }.toSet()
}
