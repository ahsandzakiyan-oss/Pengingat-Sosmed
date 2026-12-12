package id.asjelita.lessaddiction.ui.common

import android.content.res.Resources
import id.asjelita.lessaddiction.R
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

object TimeFormat {
    private fun formatter(locale: Locale) = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)

    fun clock(ms: Long, locale: Locale): String =
        formatter(locale).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun minuteOfDay(minute: Int, locale: Locale): String =
        formatter(locale).format(LocalTime.of(minute / 60, minute % 60))

    fun dateTime(ms: Long, locale: Locale): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)
            .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun date(ms: Long, locale: Locale): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
            .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    /** Hitung mundur "1:05:09" atau "25:09". */
    fun countdown(ms: Long): String {
        val total = (ms.coerceAtLeast(0) + 999) / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun dayShort(day: Int, locale: Locale): String =
        DayOfWeek.of(day).getDisplayName(TextStyle.SHORT, locale)

    /** "Setiap hari", "Hari kerja", "Akhir pekan", atau daftar singkat hari. */
    fun days(days: Set<Int>, res: Resources, locale: Locale): String = when (days) {
        (1..7).toSet() -> res.getString(R.string.days_every)
        (1..5).toSet() -> res.getString(R.string.days_weekdays)
        setOf(6, 7) -> res.getString(R.string.days_weekend)
        else -> days.sorted().joinToString(", ") { dayShort(it, locale) }
    }

    fun window(start: Int, end: Int, res: Resources, locale: Locale): String =
        if (start == end) res.getString(R.string.schedule_all_day)
        else "${minuteOfDay(start, locale)}–${minuteOfDay(end, locale)}"
}
