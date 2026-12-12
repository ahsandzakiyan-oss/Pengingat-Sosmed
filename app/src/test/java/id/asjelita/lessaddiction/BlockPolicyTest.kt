package id.asjelita.lessaddiction

import id.asjelita.lessaddiction.domain.blocking.BlockInputs
import id.asjelita.lessaddiction.domain.blocking.BlockPolicy
import id.asjelita.lessaddiction.domain.blocking.BlockSource
import id.asjelita.lessaddiction.domain.blocking.ScheduleSpec
import id.asjelita.lessaddiction.domain.blocking.SessionSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class BlockPolicyTest {

    private val zone: ZoneId = ZoneOffset.ofHours(7)

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    private fun schedule(start: Int, end: Int, days: Set<Int>, paused: Long? = null, enabled: Boolean = true) = ScheduleSpec(
        id = 1, name = "Kerja", startMinute = start, endMinute = end, enabled = enabled,
        pausedUntil = paused, days = days, apps = setOf("com.tiktok"), sites = setOf("youtube.com"),
    )

    // 2026-12-11 adalah Jumat (5), 2026-12-12 Sabtu (6)
    @Test fun dayWindowOnlyOnSelectedDays() {
        val s = schedule(8 * 60, 16 * 60, setOf(5))
        assertTrue(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 11, 9, 0)))
        assertFalse(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 11, 16, 0))) // selesai tepat 16.00
        assertFalse(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 12, 9, 0))) // Sabtu
    }

    @Test fun overnightWindowBelongsToStartDay() {
        val s = schedule(22 * 60, 6 * 60, setOf(5)) // Jumat 22.00 – Sabtu 06.00
        assertTrue(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 11, 23, 30)))
        assertTrue(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 12, 5, 59)))
        assertFalse(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 12, 6, 0)))
        assertFalse(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 12, 23, 0))) // Sabtu tidak dipilih
        assertFalse(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 11, 3, 0))) // Kamis malam tidak dipilih
    }

    @Test fun equalStartEndMeansAllDay() {
        val s = schedule(0, 0, setOf(6))
        assertTrue(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 12, 0, 0)))
        assertTrue(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 12, 23, 59)))
        assertFalse(BlockPolicy.isInWindow(s, LocalDateTime.of(2026, 12, 11, 12, 0)))
    }

    @Test fun pausedScheduleDoesNotBlockUntilPauseEnds() {
        val now = at(2026, 12, 11, 9, 0)
        val inputs = BlockInputs(schedules = listOf(schedule(8 * 60, 16 * 60, setOf(5), paused = now + 5 * 60_000)))
        val st = BlockPolicy.evaluate(inputs, now, zone)
        assertTrue(st.running.single().paused)
        assertTrue(st.blocked.isEmpty())
        val later = BlockPolicy.evaluate(inputs, now + 6 * 60_000, zone)
        assertEquals(BlockSource.SCHEDULE, later.blocked["com.tiktok"])
        assertEquals(BlockSource.SCHEDULE, later.sourceForDomain("m.youtube.com"))
    }

    @Test fun disabledScheduleNeverRuns() {
        val st = BlockPolicy.evaluate(BlockInputs(schedules = listOf(schedule(0, 0, (1..7).toSet(), enabled = false))), at(2026, 12, 11, 9, 0), zone)
        assertTrue(st.running.isEmpty())
    }

    @Test fun sessionWinsOverManualAndExpires() {
        val now = at(2026, 12, 11, 9, 0)
        val session = SessionSpec(7, "FOCUS", now - 60_000, now + 60_000, strict = true, apps = setOf("com.ig"))
        val inputs = BlockInputs(manualOn = true, blocklist = setOf("com.ig", "com.yt"), sessions = listOf(session))
        val st = BlockPolicy.evaluate(inputs, now, zone)
        assertEquals(BlockSource.FOCUS, st.blocked["com.ig"])
        assertEquals(BlockSource.MANUAL, st.blocked["com.yt"])
        assertTrue(st.strictLocked)
        val after = BlockPolicy.evaluate(inputs, now + 2 * 60_000, zone)
        assertNull(after.activeSession)
        assertEquals(listOf(7L), after.expiredSessions.map { it.id })
        assertFalse(after.strictLocked)
    }

    @Test fun allowOnlyBlocksLaunchableAppsExceptAllowed() {
        val now = at(2026, 12, 11, 9, 0)
        val session = SessionSpec(1, "QUICK", now - 1, now + 60_000, false, emptySet(), allowOnly = setOf("com.maps"))
        val st = BlockPolicy.evaluate(BlockInputs(sessions = listOf(session)), now, zone)
        val launchable = setOf("com.maps", "com.game")
        assertNull(st.sourceFor("com.maps", launchable))
        assertEquals(BlockSource.QUICK, st.sourceFor("com.game", launchable))
        assertNull(st.sourceFor("com.android.systemui", launchable)) // bukan aplikasi berikon
    }

    @Test fun domainMatchingIncludesSubdomainsOnly() {
        val now = at(2026, 12, 11, 9, 0)
        val st = BlockPolicy.evaluate(BlockInputs(manualOn = true, manualSites = setOf("youtube.com")), now, zone)
        assertEquals(BlockSource.MANUAL, st.sourceForDomain("www.YouTube.com."))
        assertNull(st.sourceForDomain("notyoutube.com"))
        assertNull(st.sourceForDomain("youtube.co"))
    }

    @Test fun normalizeDomain() {
        assertEquals("youtube.com", BlockPolicy.normalizeDomain(" https://www.YouTube.com/watch?v=1 "))
        assertEquals("m.facebook.com", BlockPolicy.normalizeDomain("m.facebook.com:443"))
        assertEquals("", BlockPolicy.normalizeDomain("not a domain"))
        assertEquals("", BlockPolicy.normalizeDomain("localhost"))
    }
}
