package id.asjelita.lessaddiction.domain.usage

/** Satu event penggunaan Android dalam bentuk sederhana (supaya logika bisa diuji tanpa Android). */
data class RawEvent(val type: Int, val pkg: String, val time: Long)

/** Hasil penghitungan: durasi per aplikasi dan sesi sosmed yang sedang berjalan. */
data class Accumulated(
    val perApp: Map<String, Long>,
    val current: String?,
    val sessionStart: Long,
    val sessionMs: Long,
)

/**
 * Menghitung lama tiap aplikasi di layar dari urutan event, bisa diumpan sedikit demi sedikit
 * (incremental) supaya layanan pengingat tidak perlu membaca ulang semua event sejak tengah malam.
 *
 * Sesi sosmed: pemakaian aplikasi di [social] secara beruntun. Jeda di antara aplikasi sosmed
 * ≤ [gapMs] (mis. lewat layar utama) masih dihitung satu sesi; layar mati mengakhiri sesi.
 */
class UsageAccumulator(val social: Set<String>, val begin: Long, private val gapMs: Long = 90_000L) {

    private val perApp = HashMap<String, Long>()
    private var fg: String? = null
    private var fgStart = 0L
    private var streakStart = 0L
    private var lastSocialEnd = 0L

    /** Waktu event terakhir yang sudah dibaca; pembacaan berikutnya dimulai dari sini. */
    var readUntil: Long = begin

    private fun close(t: Long) {
        val pkg = fg ?: return
        val ms = t - maxOf(fgStart, begin)
        if (ms > 0) perApp[pkg] = (perApp[pkg] ?: 0L) + ms
        if (pkg in social) lastSocialEnd = t
        fg = null
    }

    fun feed(e: RawEvent) {
        when (e.type) {
            RESUMED -> {
                if (e.pkg == fg) return
                close(e.time)
                fg = e.pkg
                fgStart = e.time
                if (e.pkg in social && (streakStart == 0L || e.time - lastSocialEnd > gapMs)) streakStart = e.time
            }
            PAUSED, STOPPED -> if (e.pkg == fg) close(e.time)
            SCREEN_OFF, KEYGUARD_SHOWN, SHUTDOWN -> {
                close(e.time)
                streakStart = 0L
            }
        }
    }

    /** Ringkasan sampai [now]; segmen aplikasi yang sedang terbuka ikut dihitung tanpa menutupnya. */
    fun snapshot(now: Long): Accumulated {
        val map = HashMap(perApp)
        val cur = fg
        var sessionStart = 0L
        var sessionMs = 0L
        if (cur != null) {
            val open = now - maxOf(fgStart, begin)
            if (open > 0) map[cur] = (map[cur] ?: 0L) + open
            if (cur in social && streakStart > 0) {
                sessionStart = streakStart
                sessionMs = now - streakStart
            }
        }
        return Accumulated(map, cur, sessionStart, sessionMs)
    }

    companion object {
        // Kode jenis event UsageEvents
        const val RESUMED = 1
        const val PAUSED = 2
        const val SCREEN_OFF = 16
        const val KEYGUARD_SHOWN = 17
        const val STOPPED = 23
        const val SHUTDOWN = 26
    }
}
