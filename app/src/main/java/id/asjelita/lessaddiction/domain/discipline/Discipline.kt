package id.asjelita.lessaddiction.domain.discipline

/*
 * Logika murni untuk tab Disiplin (tanpa Android), supaya bisa diuji dengan tes unit.
 * Hari disimpan sebagai epochDay (LocalDate.toEpochDay()).
 */

/** Alasan yang dipilih di layar "Tanya niat". */
enum class IntentionReason {
    SEARCH, MESSAGE, BREAK, BORED, TIME_UP;

    companion object {
        fun parse(s: String?): IntentionReason? = entries.firstOrNull { it.name == s }
    }
}

/** Perasaan yang bisa dicatat di jurnal dorongan. */
enum class Feeling {
    BORED, TIRED, STRESSED, LONELY, AVOIDING, HABIT, OTHER;

    companion object {
        fun parse(s: String?): Feeling = entries.firstOrNull { it.name == s } ?: OTHER
    }
}

/** Bagian hari, untuk melihat kapan dorongan scroll paling sering muncul. */
enum class TimeOfDay {
    EARLY, MORNING, MIDDAY, AFTERNOON, EVENING;

    companion object {
        fun ofHour(hour: Int): TimeOfDay = when (hour) {
            in 0..4 -> EARLY
            in 5..10 -> MORNING
            in 11..14 -> MIDDAY
            in 15..17 -> AFTERNOON
            else -> EVENING
        }
    }
}

/** Izin membuka aplikasi sosmed setelah menjawab "Tanya niat", berlaku sampai [until]. */
data class IntentionPass(val until: Long, val reason: IntentionReason, val minutes: Int)

enum class IntentionPrompt { OPEN, TIME_UP }

object IntentionGate {
    /**
     * Perlu menampilkan layar tanya niat atau tidak.
     * [continuing] = pengguna masih berada di aplikasi yang sama (pemeriksaan berkala), bukan baru membukanya.
     * Izin yang habis saat masih dipakai → TIME_UP; dibuka lagi setelah izin habis → OPEN (pertanyaan baru).
     */
    fun decide(
        pkg: String,
        enabled: Boolean,
        targets: Set<String>,
        pass: IntentionPass?,
        now: Long,
        continuing: Boolean,
    ): IntentionPrompt? {
        if (!enabled || pkg !in targets) return null
        if (pass == null) return if (continuing) null else IntentionPrompt.OPEN
        if (now < pass.until) return null
        return if (continuing) IntentionPrompt.TIME_UP else IntentionPrompt.OPEN
    }
}

object HabitStats {
    /**
     * Hari berturut-turut sampai hari ini. Bila hari ini belum dicentang, dihitung sampai kemarin
     * (hari ini masih bisa dikerjakan, jadi rangkaian belum putus).
     */
    fun streak(days: Set<Long>, today: Long): Int {
        var d = if (today in days) today else today - 1
        var n = 0
        while (d in days) {
            n++
            d--
        }
        return n
    }

    /** Centang untuk 7 hari terakhir, dari 6 hari lalu sampai hari ini. */
    fun lastWeek(days: Set<Long>, today: Long): List<Boolean> = (6 downTo 0).map { (today - it) in days }
}

data class UrgeSummary(
    val total: Int,
    /** Perasaan terbanyak dulu. */
    val byFeeling: List<Pair<Feeling, Int>>,
    /** Bagian hari terbanyak dulu. */
    val byTime: List<Pair<TimeOfDay, Int>>,
) {
    val topTime: TimeOfDay? get() = byTime.firstOrNull()?.first
}

object UrgeStats {
    /** [entries] = pasangan (jam 0–23, perasaan). */
    fun summarize(entries: List<Pair<Int, Feeling>>): UrgeSummary {
        val feel = entries.groupingBy { it.second }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<Feeling, Int>> { it.value }.thenBy { it.key.ordinal })
            .map { it.key to it.value }
        val time = entries.groupingBy { TimeOfDay.ofHour(it.first) }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<TimeOfDay, Int>> { it.value }.thenBy { it.key.ordinal })
            .map { it.key to it.value }
        return UrgeSummary(entries.size, feel, time)
    }
}

data class IntentionSummary(
    val prompts: Int,
    val skipped: Int,
    val bored: Int,
    val openedMinutes: Int,
)

object IntentionStats {
    /** [events] = (alasan, jadi dibuka, menit). Tanda "waktu habis" tidak dihitung sebagai pertanyaan baru. */
    fun summarize(events: List<Triple<IntentionReason?, Boolean, Int>>): IntentionSummary {
        val asks = events.filter { it.first != IntentionReason.TIME_UP }
        return IntentionSummary(
            prompts = asks.size,
            skipped = asks.count { !it.second },
            bored = asks.count { it.first == IntentionReason.BORED },
            openedMinutes = events.filter { it.second }.sumOf { it.third },
        )
    }
}

object SelfMessages {
    /** Pesan bergantian (berganti tiap menit), supaya tidak selalu sama. */
    fun pick(messages: List<String>, now: Long): String? {
        if (messages.isEmpty()) return null
        val i = ((now / 60_000L) % messages.size).toInt()
        return messages[i]
    }
}
