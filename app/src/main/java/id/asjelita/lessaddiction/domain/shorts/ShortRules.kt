package id.asjelita.lessaddiction.domain.shorts

/**
 * Aturan Short blocker: cara mengenali pemutar video pendek di tiap aplikasi.
 *
 * YouTube dan Instagram dikenali dari ID elemen layar pemutar Shorts/Reels (sama dengan yang dipakai
 * pemblokir open-source seperti Scrolless). TikTok seluruhnya video pendek, jadi aplikasinya ditutup.
 * Bila aplikasi-aplikasi itu mengubah desainnya, ID di sini perlu diperbarui.
 */
enum class ShortPlatform(
    val packages: Set<String>,
    /** ID elemen pemutar video pendek (bentuk lengkap "paket:id/nama"). */
    val playerIds: List<String>,
    /** true = seluruh aplikasi dianggap video pendek. */
    val wholeApp: Boolean,
    val label: String,
) {
    YOUTUBE(
        packages = setOf("com.google.android.youtube"),
        playerIds = listOf("com.google.android.youtube:id/reel_player_page_container"),
        wholeApp = false,
        label = "YouTube Shorts",
    ),
    INSTAGRAM(
        packages = setOf("com.instagram.android"),
        playerIds = listOf("com.instagram.android:id/clips_viewer_view_pager"),
        wholeApp = false,
        label = "Instagram Reels",
    ),
    TIKTOK(
        packages = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go"),
        playerIds = emptyList(),
        wholeApp = true,
        label = "TikTok",
    );

    companion object {
        fun forPackage(pkg: String, enabled: Set<ShortPlatform>): ShortPlatform? =
            enabled.firstOrNull { pkg in it.packages }

        fun parse(names: Set<String>): Set<ShortPlatform> =
            names.mapNotNull { n -> entries.firstOrNull { it.name == n } }.toSet()

        /**
         * Reels yang dibuka dari chat Instagram tetap boleh ditonton: layar itu punya nama pengirim,
         * waktu kirim, dan kolom balas, dan tidak punya judul "disarankan".
         */
        val INSTAGRAM_DM_REQUIRED = listOf(
            "com.instagram.android:id/sender_username_or_fullname",
            "com.instagram.android:id/sender_timestamp",
            "com.instagram.android:id/reply_bar_edittext",
        )
        const val INSTAGRAM_DM_FORBIDDEN = "com.instagram.android:id/suggested_title"

        /**
         * Keputusan murni: blokir atau tidak, berdasarkan ID elemen yang terlihat di layar.
         * [visibleIds] cukup berisi ID yang ditanyakan (pemutar + penanda chat).
         */
        fun shouldBlock(platform: ShortPlatform, visibleIds: Set<String>): Boolean {
            if (platform.wholeApp) return true
            if (platform.playerIds.none { it in visibleIds }) return false
            if (platform == INSTAGRAM) {
                val fromChat = INSTAGRAM_DM_REQUIRED.all { it in visibleIds } && INSTAGRAM_DM_FORBIDDEN !in visibleIds
                if (fromChat) return false
            }
            return true
        }

        /** Semua ID yang perlu diperiksa untuk satu platform. */
        fun idsToCheck(platform: ShortPlatform): List<String> =
            if (platform == INSTAGRAM) platform.playerIds + INSTAGRAM_DM_REQUIRED + INSTAGRAM_DM_FORBIDDEN else platform.playerIds
    }
}
