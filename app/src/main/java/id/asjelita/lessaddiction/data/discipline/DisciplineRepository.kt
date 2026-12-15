package id.asjelita.lessaddiction.data.discipline

import android.content.Context
import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.db.HabitCheckEntity
import id.asjelita.lessaddiction.data.db.HabitEntity
import id.asjelita.lessaddiction.data.db.IntentionEventEntity
import id.asjelita.lessaddiction.data.db.PlanItemEntity
import id.asjelita.lessaddiction.data.db.ReflectionEntity
import id.asjelita.lessaddiction.data.db.SelfMessageEntity
import id.asjelita.lessaddiction.data.db.UrgeLogEntity
import id.asjelita.lessaddiction.domain.discipline.Feeling
import id.asjelita.lessaddiction.domain.discipline.IntentionReason
import id.asjelita.lessaddiction.domain.discipline.SelfMessages
import id.asjelita.lessaddiction.engine.widget.RoutineWidgetProvider
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Rutinitas yang ditampilkan: kebiasaan + selesai hari ini atau belum. */
data class HabitToday(val habit: HabitEntity, val done: Boolean)

/**
 * Data tab Disiplin: rutinitas, rencana, refleksi, jurnal dorongan, pesan untuk diri sendiri,
 * dan riwayat "Tanya niat". Semua tersimpan di HP saja.
 */
class DisciplineRepository(private val ctx: Context, private val db: AppDatabase) {

    private val dao get() = db.discipline()

    // ---------- Rutinitas ----------
    val habits: Flow<List<HabitEntity>> = dao.observeHabits()

    fun checksSince(fromDay: Long): Flow<List<HabitCheckEntity>> = dao.observeChecks(fromDay)

    suspend fun habitsToday(): List<HabitToday> {
        val done = dao.checkedOn(today()).toSet()
        return dao.habits().map { HabitToday(it, it.id in done) }
    }

    suspend fun addHabit(name: String): Boolean {
        val n = name.trim().take(MAX_HABIT_LEN)
        if (n.isEmpty() || dao.habitCount() >= MAX_HABITS) return false
        dao.insertHabit(HabitEntity(name = n, position = dao.maxHabitPosition() + 1, createdAt = System.currentTimeMillis()))
        routineChanged()
        return true
    }

    suspend fun renameHabit(id: Long, name: String) {
        val n = name.trim().take(MAX_HABIT_LEN)
        if (n.isEmpty()) return
        dao.renameHabit(id, n)
        routineChanged()
    }

    suspend fun deleteHabit(id: Long) {
        dao.deleteHabit(id)
        routineChanged()
    }

    suspend fun setHabitDone(id: Long, done: Boolean, day: Long = today()) {
        if (done) dao.insertCheck(HabitCheckEntity(id, day)) else dao.deleteCheck(id, day)
        routineChanged()
    }

    /** Untuk widget: balik status hari ini. */
    suspend fun toggleHabitToday(id: Long) {
        val day = today()
        if (dao.deleteCheck(id, day) == 0) dao.insertCheck(HabitCheckEntity(id, day))
        routineChanged()
    }

    // ---------- Rencana ----------
    fun plans(fromDay: Long, toDay: Long): Flow<List<PlanItemEntity>> = dao.observePlans(fromDay, toDay)

    suspend fun plansFor(day: Long): List<PlanItemEntity> = dao.plansFor(day)

    suspend fun addPlan(day: Long, text: String): Boolean {
        val t = text.trim().take(MAX_PLAN_LEN)
        val current = dao.plansFor(day)
        if (t.isEmpty() || current.size >= MAX_PLANS) return false
        dao.insertPlan(PlanItemEntity(day = day, text = t, position = (current.maxOfOrNull { it.position } ?: -1) + 1))
        return true
    }

    suspend fun editPlan(id: Long, text: String) {
        val t = text.trim().take(MAX_PLAN_LEN)
        if (t.isNotEmpty()) dao.setPlanText(id, t)
    }

    suspend fun setPlanDone(id: Long, done: Boolean) = dao.setPlanDone(id, done)
    suspend fun deletePlan(id: Long) = dao.deletePlan(id)

    // ---------- Refleksi ----------
    fun reflections(fromDay: Long): Flow<List<ReflectionEntity>> = dao.observeReflections(fromDay)

    suspend fun saveReflection(day: Long, rating: Int, note: String) =
        dao.upsertReflection(ReflectionEntity(day, rating.coerceIn(0, 2), note.trim().take(MAX_NOTE_LEN), System.currentTimeMillis()))

    // ---------- Jurnal dorongan ----------
    fun urges(since: Long): Flow<List<UrgeLogEntity>> = dao.observeUrges(since)

    suspend fun logUrge(feeling: Feeling, note: String = "", pkg: String? = null) {
        val now = System.currentTimeMillis()
        dao.insertUrge(UrgeLogEntity(time = now, feeling = feeling.name, note = note.trim().take(MAX_NOTE_LEN), packageName = pkg))
        dao.deleteUrgesBefore(now - KEEP_MS)
    }

    suspend fun deleteUrge(id: Long) = dao.deleteUrge(id)

    // ---------- Pesan untuk diri sendiri ----------
    val messages: Flow<List<SelfMessageEntity>> = dao.observeMessages()

    suspend fun addMessage(text: String): Boolean {
        val t = text.trim().take(MAX_MESSAGE_LEN)
        if (t.isEmpty() || dao.messageCount() >= MAX_MESSAGES) return false
        dao.insertMessage(SelfMessageEntity(text = t, createdAt = System.currentTimeMillis()))
        return true
    }

    suspend fun editMessage(id: Long, text: String) {
        val t = text.trim().take(MAX_MESSAGE_LEN)
        if (t.isNotEmpty()) dao.setMessageText(id, t)
    }

    suspend fun deleteMessage(id: Long) = dao.deleteMessage(id)

    /** Satu pesan untuk ditampilkan sekarang, atau null bila belum ada. */
    suspend fun pickMessage(): String? =
        runCatching { SelfMessages.pick(dao.messages().map { it.text }, System.currentTimeMillis()) }.getOrNull()

    // ---------- Tanya niat ----------
    fun intentions(since: Long): Flow<List<IntentionEventEntity>> = dao.observeIntentions(since)

    suspend fun logIntention(pkg: String, reason: IntentionReason?, opened: Boolean, minutes: Int) {
        val now = System.currentTimeMillis()
        dao.insertIntention(IntentionEventEntity(time = now, packageName = pkg, reason = reason?.name ?: "NONE", opened = opened, minutes = minutes))
        dao.deleteIntentionsBefore(now - KEEP_MS)
    }

    private fun routineChanged() = RoutineWidgetProvider.refreshAll(ctx)

    companion object {
        const val MAX_HABITS = 12
        const val MAX_HABIT_LEN = 60
        const val MAX_PLANS = 3
        const val MAX_PLAN_LEN = 80
        const val MAX_NOTE_LEN = 200
        const val MAX_MESSAGES = 10
        const val MAX_MESSAGE_LEN = 140
        /** Riwayat jurnal dan tanya niat disimpan 180 hari. */
        private const val KEEP_MS = 180L * 24 * 60 * 60 * 1000

        fun today(): Long = LocalDate.now().toEpochDay()
    }
}
