package id.asjelita.lessaddiction

import id.asjelita.lessaddiction.domain.shorts.ShortPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortRulesTest {
    private val ytPlayer = "com.google.android.youtube:id/reel_player_page_container"
    private val igPlayer = "com.instagram.android:id/clips_viewer_view_pager"

    @Test fun onlyEnabledPlatformsMatch() {
        val enabled = setOf(ShortPlatform.YOUTUBE)
        assertEquals(ShortPlatform.YOUTUBE, ShortPlatform.forPackage("com.google.android.youtube", enabled))
        assertNull(ShortPlatform.forPackage("com.instagram.android", enabled))
    }

    @Test fun youtubeBlocksOnlyThePlayer() {
        assertTrue(ShortPlatform.shouldBlock(ShortPlatform.YOUTUBE, setOf(ytPlayer)))
        assertFalse(ShortPlatform.shouldBlock(ShortPlatform.YOUTUBE, emptySet())) // beranda, pencarian, video biasa
    }

    @Test fun instagramReelsFromChatAreAllowed() {
        val chat = ShortPlatform.INSTAGRAM_DM_REQUIRED.toSet() + igPlayer
        assertFalse(ShortPlatform.shouldBlock(ShortPlatform.INSTAGRAM, chat))
        assertTrue(ShortPlatform.shouldBlock(ShortPlatform.INSTAGRAM, chat + ShortPlatform.INSTAGRAM_DM_FORBIDDEN))
        assertTrue(ShortPlatform.shouldBlock(ShortPlatform.INSTAGRAM, setOf(igPlayer)))
    }

    @Test fun tiktokIsWholeApp() {
        assertTrue(ShortPlatform.shouldBlock(ShortPlatform.TIKTOK, emptySet()))
    }

    @Test fun parseIgnoresUnknownNames() {
        assertEquals(setOf(ShortPlatform.INSTAGRAM), ShortPlatform.parse(setOf("INSTAGRAM", "SNAPCHAT")))
    }
}
