package id.asjelita.lessaddiction

import id.asjelita.lessaddiction.data.backup.BackupAllowlist
import id.asjelita.lessaddiction.data.backup.BackupApp
import id.asjelita.lessaddiction.data.backup.BackupCodec
import id.asjelita.lessaddiction.data.backup.BackupData
import id.asjelita.lessaddiction.data.backup.BackupSchedule
import id.asjelita.lessaddiction.data.backup.BackupSettings
import id.asjelita.lessaddiction.data.backup.BackupTask
import id.asjelita.lessaddiction.data.backup.BackupSite
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private val sample = BackupData(
        createdAt = 1_700_000_000_000,
        appVersion = "1.0.0",
        settings = BackupSettings(
            "LIGHT", true, 5, 90, setOf("com.instagram.android"), true, setOf("YOUTUBE"),
            intentionEnabled = true, intentionPauseSec = 20, planReminderEnabled = true, planReminderMinute = 21 * 60 + 30,
        ),
        habits = listOf("Belajar 1 jam", "Tidur jam 10"),
        selfMessages = listOf("Ingat tujuanmu. Kamu bisa."),
        apps = listOf(BackupApp("com.zhiliaoapp.musically", "TikTok", true)),
        sites = listOf(BackupSite("youtube.com", "Video", false)),
        allowlists = listOf(BackupAllowlist("Kerja", setOf("com.whatsapp"))),
        tasks = listOf(BackupTask("Siapkan materi kuliah", false), BackupTask("Bayar listrik", true)),
        schedules = listOf(
            BackupSchedule("Praktik", 8 * 60, 16 * 60, true, setOf(1, 2, 3, 4, 5), emptySet(), setOf("youtube.com"), "Kerja"),
        ),
    )

    @Test fun roundTrip() {
        assertEquals(sample, BackupCodec.decode(BackupCodec.encode(sample)))
    }

    @Test fun olderBackupWithoutDisciplineStillReads() {
        val o = JSONObject(BackupCodec.encode(sample))
        o.remove("habits")
        o.remove("selfMessages")
        o.getJSONObject("settings").remove("intentionEnabled")
        val d = BackupCodec.decode(o.toString())!!
        assertTrue(d.habits.isEmpty())
        assertTrue(d.selfMessages.isEmpty())
        assertEquals(false, d.settings.intentionEnabled)
    }

    @Test fun rejectsOtherFilesAndFutureVersions() {
        assertNull(BackupCodec.decode("not json"))
        assertNull(BackupCodec.decode("""{"format":"something-else","version":1,"settings":{}}"""))
        val future = JSONObject(BackupCodec.encode(sample)).put("version", 99).toString()
        assertNull(BackupCodec.decode(future))
    }

    @Test fun skipsInvalidEntriesAndClampsValues() {
        val o = JSONObject(BackupCodec.encode(sample))
        o.getJSONObject("settings").put("reminderIntervalMin", 100000).put("theme", "PINK")
        o.getJSONArray("blockedApps").put(JSONObject().put("packageName", "../../etc").put("enabled", true))
        o.getJSONArray("websites").put(JSONObject().put("domain", "not a domain"))
        o.getJSONArray("schedules").put(JSONObject().put("name", "Rusak").put("startMinute", 5000).put("endMinute", 10).put("days", org.json.JSONArray(listOf(1))))
        val d = BackupCodec.decode(o.toString())!!
        assertEquals(240, d.settings.reminderIntervalMin)
        assertEquals("DARK", d.settings.theme)
        assertEquals(1, d.apps.size)
        assertEquals(1, d.sites.size)
        assertEquals(1, d.schedules.size)
    }

    @Test fun unknownAllowlistReferenceIsDropped() {
        val o = JSONObject(BackupCodec.encode(sample))
        o.getJSONArray("schedules").getJSONObject(0).put("allowlist", "Tidak ada")
        assertNull(BackupCodec.decode(o.toString())!!.schedules[0].allowlistName)
    }

    @Test fun doesNotContainUsageHistory() {
        val text = BackupCodec.encode(sample)
        assertTrue("usage" !in JSONObject(text).keySet().joinToString())
    }
}
