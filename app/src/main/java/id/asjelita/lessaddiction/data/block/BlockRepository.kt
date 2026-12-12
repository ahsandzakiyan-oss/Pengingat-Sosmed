package id.asjelita.lessaddiction.data.block

import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.db.BlockEventEntity
import id.asjelita.lessaddiction.data.db.BlockedAppEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BlockRepository(private val db: AppDatabase) {

    val blockedApps: Flow<List<BlockedAppEntity>> = db.blockedApps().observeAll()

    val enabledPackages: Flow<Set<String>> = db.blockedApps().observeEnabledPackages().map { it.toSet() }

    suspend fun add(apps: List<Pair<String, String>>) {
        val now = System.currentTimeMillis()
        db.blockedApps().upsert(apps.map { (pkg, label) -> BlockedAppEntity(pkg, label, enabled = true, addedAt = now) })
    }

    suspend fun setEnabled(pkg: String, enabled: Boolean) = db.blockedApps().setEnabled(pkg, enabled)

    suspend fun remove(pkg: String) = db.blockedApps().delete(pkg)

    suspend fun logBlock(pkg: String, source: String) =
        db.blockEvents().insert(BlockEventEntity(time = System.currentTimeMillis(), packageName = pkg, source = source))
}
