package id.asjelita.lessaddiction

import id.asjelita.lessaddiction.domain.discipline.Feeling
import id.asjelita.lessaddiction.domain.discipline.HabitStats
import id.asjelita.lessaddiction.domain.discipline.IntentionGate
import id.asjelita.lessaddiction.domain.discipline.IntentionPass
import id.asjelita.lessaddiction.domain.discipline.IntentionPrompt
import id.asjelita.lessaddiction.domain.discipline.IntentionReason
import id.asjelita.lessaddiction.domain.discipline.IntentionStats
import id.asjelita.lessaddiction.domain.discipline.SelfMessages
import id.asjelita.lessaddiction.domain.discipline.TimeOfDay
import id.asjelita.lessaddiction.domain.discipline.UrgeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisciplineTest {

    private val yt = "com.google.android.youtube"
    private val targets = setOf(yt)

    @Test fun gateAsksOnOpenOnlyForChosenApps() {
        assertEquals(IntentionPrompt.OPEN, IntentionGate.decide(yt, true, targets, null, 1_000, continuing = false))
        assertNull(IntentionGate.decide("com.whatsapp", true, targets, null, 1_000, continuing = false))
        assertNull(IntentionGate.decide(yt, false, targets, null, 1_000, continuing = false))
        // Dinyalakan saat aplikasi sudah terbuka: tidak langsung mengganggu.
        assertNull(IntentionGate.decide(yt, true, targets, null, 1_000, continuing = true))
    }

    @Test fun gateRespectsPassAndTimeUp() {
        val pass = IntentionPass(until = 10_000, reason = IntentionReason.SEARCH, minutes = 5)
        assertNull(IntentionGate.decide(yt, true, targets, pass, 9_999, continuing = true))
        assertNull(IntentionGate.decide(yt, true, targets, pass, 9_999, continuing = false))
        assertEquals(IntentionPrompt.TIME_UP, IntentionGate.decide(yt, true, targets, pass, 10_000, continuing = true))
        // Dibuka lagi setelah waktunya habis: pertanyaan baru, bukan "waktu habis".
        assertEquals(IntentionPrompt.OPEN, IntentionGate.decide(yt, true, targets, pass, 50_000, continuing = false))
    }

    @Test fun streakCountsBackFromTodayOrYesterday() {
        assertEquals(3, HabitStats.streak(setOf(8, 9, 10), today = 10))
        assertEquals(3, HabitStats.streak(setOf(7, 8, 9), today = 10)) // hari ini belum dicentang
        assertEquals(1, HabitStats.streak(setOf(5, 10), today = 10))
        assertEquals(0, HabitStats.streak(setOf(5, 6), today = 10))
        assertEquals(0, HabitStats.streak(emptySet(), today = 10))
        assertEquals(listOf(false, false, false, false, true, false, true), HabitStats.lastWeek(setOf(8, 10, 1), today = 10))
    }

    @Test fun urgeSummaryFindsTopFeelingAndTime() {
        val s = UrgeStats.summarize(
            listOf(21 to Feeling.BORED, 22 to Feeling.BORED, 23 to Feeling.TIRED, 9 to Feeling.STRESSED, 2 to Feeling.BORED),
        )
        assertEquals(5, s.total)
        assertEquals(Feeling.BORED to 3, s.byFeeling.first())
        assertEquals(TimeOfDay.EVENING, s.topTime)
        assertNull(UrgeStats.summarize(emptyList()).topTime)
    }

    @Test fun timeOfDayBuckets() {
        assertEquals(TimeOfDay.EARLY, TimeOfDay.ofHour(0))
        assertEquals(TimeOfDay.MORNING, TimeOfDay.ofHour(5))
        assertEquals(TimeOfDay.MIDDAY, TimeOfDay.ofHour(14))
        assertEquals(TimeOfDay.AFTERNOON, TimeOfDay.ofHour(17))
        assertEquals(TimeOfDay.EVENING, TimeOfDay.ofHour(23))
    }

    @Test fun intentionSummaryIgnoresTimeUpAsNewQuestion() {
        val s = IntentionStats.summarize(
            listOf(
                Triple(IntentionReason.BORED, false, 0),
                Triple(IntentionReason.SEARCH, true, 10),
                Triple(IntentionReason.TIME_UP, true, 5),
                Triple(null, false, 0),
            ),
        )
        assertEquals(3, s.prompts)
        assertEquals(2, s.skipped)
        assertEquals(1, s.bored)
        assertEquals(15, s.openedMinutes)
    }

    @Test fun selfMessageRotates() {
        assertNull(SelfMessages.pick(emptyList(), 0))
        val list = listOf("a", "b", "c")
        assertEquals("a", SelfMessages.pick(list, 0))
        assertEquals("b", SelfMessages.pick(list, 60_000))
        assertEquals("a", SelfMessages.pick(list, 180_000))
    }
}
