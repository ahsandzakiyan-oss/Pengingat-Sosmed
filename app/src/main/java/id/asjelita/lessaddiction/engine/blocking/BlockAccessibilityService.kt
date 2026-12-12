package id.asjelita.lessaddiction.engine.blocking

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import id.asjelita.lessaddiction.LessAddictionApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Mesin blokir aplikasi.
 *
 * Hanya mendengarkan event "jendela berganti" untuk mengetahui nama paket aplikasi
 * yang baru dibuka. Tidak membaca isi layar (canRetrieveWindowContent = false),
 * tidak mengetik, dan tidak mengirim data ke mana pun.
 */
class BlockAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var blocked: Set<String> = emptySet()
    @Volatile private var active = false
    @Volatile private var essentials: Set<String> = emptySet()

    private var lastPkg: String? = null
    private var lastAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        essentials = EssentialApps.get(this)
        val c = (application as LessAddictionApp).container
        scope.launch {
            combine(c.blocks.enabledPackages, c.settings.settings) { pkgs, s -> pkgs to s.blockingActive }
                .collect { (pkgs, on) ->
                    blocked = pkgs
                    active = on
                }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (!active || pkg !in blocked || pkg in essentials) return

        val now = SystemClock.elapsedRealtime()
        if (pkg == lastPkg && now - lastAt < 1_500) return
        lastPkg = pkg
        lastAt = now

        // Pindahkan aplikasi yang diblokir ke belakang, lalu tampilkan layar blokir.
        performGlobalAction(GLOBAL_ACTION_HOME)
        BlockActivity.show(this, pkg)

        val c = (application as LessAddictionApp).container
        scope.launch { runCatching { c.blocks.logBlock(pkg, "MANUAL") } }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun isEnabled(ctx: Context): Boolean {
            val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?: return false
            val me = ComponentName(ctx, BlockAccessibilityService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        /** Membuka halaman pengaturan Aksesibilitas (langsung ke LessAddiction bila HP mendukung). */
        fun openSettings(ctx: Context) {
            val me = ComponentName(ctx, BlockAccessibilityService::class.java).flattenToString()
            val direct = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                .putExtra(Intent.EXTRA_COMPONENT_NAME, me)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                ctx.startActivity(direct)
            } catch (e: Exception) {
                ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
