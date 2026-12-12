package id.asjelita.lessaddiction.data.usage

import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.db.UsageHistoryEntity
import id.asjelita.lessaddiction.engine.analytics.UsageReader
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Menyimpan ringkasan pemakaian per hari, supaya grafik mingguan/bulanan tetap lengkap
 * walaupun Android hanya menyimpan event rinci beberapa hari.
 * Hari yang sudah lewat diisi dari event Android selama event-nya masih tersedia.
 */
class UsageHistoryRecorder(private val db: AppDatabase, private val reader: UsageReader) {

    private val lock = Mutex()
    @Volatile private var lastRun = 0L

    suspend fun backfill(days: Int = 9, force: Boolean = false) = lock.withLock {
        val now = System.currentTimeMillis()
        if (!force && now - lastRun < 60 * 60_000L) return@withLock
        if (!reader.hasAccess()) return@withLock
        lastRun = now
        val dao = db.usageHistory()
        val today = LocalDate.now()
        for (d in 1..days) {
            val date = today.minusDays(d.toLong())
            val start = UsageReader.startOfDay(date)
            if (dao.countDay(start) > 0) continue
            val end = UsageReader.startOfDay(date.plusDays(1))
            val snap = reader.read(start, end, emptySet())
            val rows = snap.apps.map { UsageHistoryEntity(start, it.packageName, it.durationMs) } +
                UsageHistoryEntity(start, DAY_MARKER, snap.screenTimeMs)
            dao.upsert(rows)
        }
        // Batas penyimpanan
        dao.deleteBefore(UsageReader.startOfDay(today.minusDays(400)))
        db.blockEvents().deleteBefore(UsageReader.startOfDay(today.minusDays(90)))
    }

    companion object {
        /** Baris penanda "hari ini sudah dicatat" (juga dipakai bila HP tidak dipakai seharian). */
        const val DAY_MARKER = "__day__"
    }
}
