package id.asjelita.lessaddiction.engine.analytics

import android.content.res.Resources
import id.asjelita.lessaddiction.R

object Durations {
    fun format(res: Resources, ms: Long): String {
        val totalMin = (ms / 60_000L).toInt()
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) res.getString(R.string.dur_hm, h, m) else res.getString(R.string.dur_m, m)
    }

    fun formatMinutes(res: Resources, minutes: Int): String = format(res, minutes * 60_000L)
}
