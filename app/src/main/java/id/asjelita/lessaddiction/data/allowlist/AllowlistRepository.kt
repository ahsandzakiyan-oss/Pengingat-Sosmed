package id.asjelita.lessaddiction.data.allowlist

import id.asjelita.lessaddiction.data.db.AllowlistEntity
import id.asjelita.lessaddiction.data.db.AllowlistWithApps
import id.asjelita.lessaddiction.data.db.AppDatabase
import kotlinx.coroutines.flow.Flow

class AllowlistRepository(private val db: AppDatabase) {

    val all: Flow<List<AllowlistWithApps>> = db.allowlists().observeAll()

    suspend fun get(id: Long): AllowlistWithApps? = db.allowlists().get(id)

    suspend fun save(id: Long, name: String, apps: Set<String>): Long {
        val existing = if (id != 0L) db.allowlists().get(id)?.list else null
        return db.allowlists().save(
            AllowlistEntity(id = id, name = name.trim(), createdAt = existing?.createdAt ?: System.currentTimeMillis()),
            apps,
        )
    }

    suspend fun delete(id: Long) = db.allowlists().remove(id)
}
