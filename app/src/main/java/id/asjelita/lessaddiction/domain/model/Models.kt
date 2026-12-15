package id.asjelita.lessaddiction.domain.model

enum class ThemeMode { DARK, LIGHT, SYSTEM }

/** Pengaturan pengguna yang disimpan di DataStore. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val reminderEnabled: Boolean = false,
    val reminderIntervalMin: Int = 15,
    val dailyLimitMin: Int = 60,
    val socialApps: Set<String> = KnownApps.defaultSelection,
    val onboardingDone: Boolean = false,
    /** Saklar "Blokir sekarang". Di Fase 3 ditambah Blokir Cepat dan jadwal. */
    val blockingActive: Boolean = false,
    /** Tampilkan pengingat di atas aplikasi (overlay); bila izin tidak ada, dipakai notifikasi. */
    val reminderOverlay: Boolean = true,
    /** Blokir situs lewat VPN lokal (Fase 4). */
    val siteBlockingEnabled: Boolean = false,
    /** Short blocker: nama ShortPlatform yang dinyalakan (YOUTUBE, INSTAGRAM, TIKTOK). */
    val shortBlock: Set<String> = emptySet(),
    /** Tampilkan tugas yang belum selesai di pop-up pengingat dan layar blokir. */
    val showTasksInPopups: Boolean = true,
    /** Tanya niat sebelum membuka aplikasi sosmed (lewat layanan Aksesibilitas). */
    val intentionEnabled: Boolean = false,
    /** Lama jeda napas sebelum pertanyaan muncul, dalam detik. */
    val intentionPauseSec: Int = 10,
    /** Notifikasi malam untuk refleksi dan rencana besok. */
    val planReminderEnabled: Boolean = false,
    /** Jam notifikasi malam, menit sejak tengah malam. */
    val planReminderMinute: Int = 21 * 60,
)

/** Pemakaian satu aplikasi hari ini, diukur dari data penggunaan Android. */
data class AppUsage(
    val packageName: String,
    val label: String,
    val durationMs: Long,
    val isSocial: Boolean,
)

/** Ringkasan pemakaian hari ini. Semua angka adalah pemakaian asli perangkat. */
data class UsageSnapshot(
    val apps: List<AppUsage> = emptyList(),
    val screenTimeMs: Long = 0,
    val socialMs: Long = 0,
    val sessionMs: Long = 0,
    val sessionStart: Long = 0,
    val currentPackage: String? = null,
)

data class KnownApp(val packageName: String, val label: String, val defaultOn: Boolean)

object KnownApps {
    val all = listOf(
        KnownApp("com.instagram.android", "Instagram", true),
        KnownApp("com.zhiliaoapp.musically", "TikTok", true),
        KnownApp("com.ss.android.ugc.trill", "TikTok", true),
        KnownApp("com.zhiliaoapp.musically.go", "TikTok Lite", true),
        KnownApp("com.google.android.youtube", "YouTube", true),
        KnownApp("com.facebook.katana", "Facebook", true),
        KnownApp("com.facebook.lite", "Facebook Lite", true),
        KnownApp("com.instagram.barcelona", "Threads", true),
        KnownApp("com.twitter.android", "X", true),
        KnownApp("com.snapchat.android", "Snapchat", true),
        KnownApp("com.whatsapp", "WhatsApp", false),
        KnownApp("org.telegram.messenger", "Telegram", false),
    )
    val defaultSelection: Set<String> = all.filter { it.defaultOn }.map { it.packageName }.toSet()
}
