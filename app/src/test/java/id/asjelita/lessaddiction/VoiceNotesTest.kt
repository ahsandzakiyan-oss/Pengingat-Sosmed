package id.asjelita.lessaddiction

import id.asjelita.lessaddiction.data.tasks.VoiceNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceNotesTest {

    @Test fun onlyOwnFileNamesAreAccepted() {
        assertTrue(VoiceNotes.isSafeName("vn_1734567890123.m4a"))
        assertFalse(VoiceNotes.isSafeName("../databases/lessaddiction.db"))
        assertFalse(VoiceNotes.isSafeName("vn_1/../../x.m4a"))
        assertFalse(VoiceNotes.isSafeName("vn_abc.m4a"))
        assertFalse(VoiceNotes.isSafeName(null))
    }

    @Test fun orphansSkipUsedAndFreshFiles() {
        val now = 100_000_000L
        val files = listOf(
            "vn_1.m4a" to now - VoiceNotes.GRACE_MS - 1, // tidak dipakai, lama → hapus
            "vn_2.m4a" to now - VoiceNotes.GRACE_MS - 1, // dipakai tugas → simpan
            "vn_3.m4a" to now - 1_000, // baru direkam, belum dipasang → simpan
        )
        assertEquals(listOf("vn_1.m4a"), VoiceNotes.orphans(files, setOf("vn_2.m4a"), now))
    }

    @Test fun durationFormat() {
        assertEquals("0:00", VoiceNotes.formatMs(0))
        assertEquals("0:07", VoiceNotes.formatMs(7_900))
        assertEquals("5:00", VoiceNotes.formatMs(300_000))
    }
}
