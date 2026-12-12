package id.asjelita.lessaddiction.data.websites

import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.db.BlockedWebsiteEntity
import id.asjelita.lessaddiction.domain.blocking.BlockPolicy
import kotlinx.coroutines.flow.Flow

class WebsiteRepository(private val db: AppDatabase) {

    val all: Flow<List<BlockedWebsiteEntity>> = db.websites().observeAll()

    /** Mengembalikan false bila domain tidak valid atau sudah ada. */
    suspend fun add(input: String, category: String): Boolean {
        val domain = BlockPolicy.normalizeDomain(input)
        if (domain.isEmpty()) return false
        val id = db.websites().insert(
            BlockedWebsiteEntity(domain = domain, category = category.trim(), enabled = true, addedAt = System.currentTimeMillis()),
        )
        return id != -1L
    }

    suspend fun addAll(domains: List<String>, category: String) {
        domains.forEach { add(it, category) }
    }

    suspend fun edit(site: BlockedWebsiteEntity, input: String, category: String): Boolean {
        val domain = BlockPolicy.normalizeDomain(input)
        if (domain.isEmpty()) return false
        db.websites().update(site.copy(domain = domain, category = category.trim()))
        return true
    }

    suspend fun setEnabled(id: Long, on: Boolean) = db.websites().setEnabled(id, on)

    suspend fun delete(id: Long) = db.websites().delete(id)

    companion object {
        /** Paket situs siap pakai, supaya tidak perlu mengetik satu per satu. */
        val PRESETS: Map<String, List<String>> = mapOf(
            "Social" to listOf("facebook.com", "instagram.com", "tiktok.com", "x.com", "twitter.com", "threads.net", "snapchat.com", "reddit.com"),
            "Video" to listOf("youtube.com", "netflix.com", "vidio.com", "twitch.tv"),
            "News" to listOf("detik.com", "kompas.com", "tribunnews.com", "cnnindonesia.com"),
            "Shopping" to listOf("shopee.co.id", "tokopedia.com", "lazada.co.id", "tiktokshop.com"),
        )
    }
}
