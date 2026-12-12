package id.asjelita.lessaddiction

import id.asjelita.lessaddiction.domain.usage.RawEvent
import id.asjelita.lessaddiction.domain.usage.UsageAccumulator
import id.asjelita.lessaddiction.domain.usage.UsageAccumulator.Companion.PAUSED
import id.asjelita.lessaddiction.domain.usage.UsageAccumulator.Companion.RESUMED
import id.asjelita.lessaddiction.domain.usage.UsageAccumulator.Companion.SCREEN_OFF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageAccumulatorTest {
    private val min = 60_000L
    private val t0 = 1_700_000_000_000L // waktu nyata, bukan 0

    @Test fun countsForegroundTimeAndOpenSegment() {
        val acc = UsageAccumulator(setOf("tt"), begin = t0)
        acc.feed(RawEvent(RESUMED, "tt", t0 + 0))
        acc.feed(RawEvent(PAUSED, "tt", t0 + 10 * min))
        acc.feed(RawEvent(RESUMED, "maps", t0 + 10 * min))
        val s = acc.snapshot(t0 + 15 * min)
        assertEquals(10 * min, s.perApp["tt"])
        assertEquals(5 * min, s.perApp["maps"])
        assertEquals("maps", s.current)
        assertEquals(0L, s.sessionMs) // aplikasi sekarang bukan sosmed
    }

    @Test fun sessionContinuesAcrossShortGapsBetweenSocialApps() {
        val acc = UsageAccumulator(setOf("tt", "ig"), begin = t0)
        acc.feed(RawEvent(RESUMED, "tt", t0 + 0))
        acc.feed(RawEvent(RESUMED, "launcher", t0 + 5 * min))
        acc.feed(RawEvent(RESUMED, "ig", t0 + 5 * min + 30_000)) // jeda 30 detik
        val s = acc.snapshot(t0 + 12 * min)
        assertEquals(12 * min, s.sessionMs)
    }

    @Test fun screenOffEndsSession() {
        val acc = UsageAccumulator(setOf("tt"), begin = t0)
        acc.feed(RawEvent(RESUMED, "tt", t0 + 0))
        acc.feed(RawEvent(SCREEN_OFF, "android", t0 + 5 * min))
        acc.feed(RawEvent(RESUMED, "tt", t0 + 20 * min))
        val s = acc.snapshot(t0 + 22 * min)
        assertEquals(2 * min, s.sessionMs)
        assertEquals(7 * min, s.perApp["tt"])
    }

    @Test fun incrementalFeedingEqualsOneShot() {
        val events = listOf(
            RawEvent(RESUMED, "tt", t0 + 0), RawEvent(PAUSED, "tt", t0 + 3 * min),
            RawEvent(RESUMED, "ig", t0 + 3 * min), RawEvent(SCREEN_OFF, "android", t0 + 9 * min),
            RawEvent(RESUMED, "tt", t0 + 11 * min),
        )
        val one = UsageAccumulator(setOf("tt", "ig"), t0).apply { events.forEach { feed(it) } }.snapshot(t0 + 13 * min)
        val inc = UsageAccumulator(setOf("tt", "ig"), t0)
        events.take(2).forEach { inc.feed(it) }
        inc.snapshot(t0 + 4 * min) // snapshot di tengah tidak boleh mengubah keadaan
        events.drop(2).forEach { inc.feed(it) }
        assertEquals(one, inc.snapshot(t0 + 13 * min))
    }

    @Test fun nothingOpenAtStart() {
        assertNull(UsageAccumulator(emptySet(), t0).snapshot(t0 + 5).current)
    }
}
