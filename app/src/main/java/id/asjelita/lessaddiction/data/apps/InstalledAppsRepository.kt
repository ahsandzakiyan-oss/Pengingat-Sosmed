package id.asjelita.lessaddiction.data.apps

import android.content.Context
import android.content.Intent
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import id.asjelita.lessaddiction.engine.blocking.EssentialApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledApp(val packageName: String, val label: String)

/** Daftar aplikasi yang muncul di laci aplikasi, beserta ikonnya. */
class InstalledAppsRepository(context: Context) {

    private val ctx = context.applicationContext
    private val icons = LruCache<String, ImageBitmap>(200)

    /** Semua aplikasi yang bisa dibuka pengguna, kecuali aplikasi penting yang tidak boleh diblokir. */
    suspend fun launchableApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        val essentials = EssentialApps.get(ctx)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg in essentials) return@mapNotNull null
                InstalledApp(pkg, ri.loadLabel(pm).toString())
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    suspend fun icon(pkg: String): ImageBitmap? {
        icons.get(pkg)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                ctx.packageManager.getApplicationIcon(pkg).toBitmap(width = 96, height = 96).asImageBitmap()
            }.getOrNull()?.also { icons.put(pkg, it) }
        }
    }
}
