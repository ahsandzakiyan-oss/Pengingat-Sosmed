package id.asjelita.lessaddiction.engine.blocking

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import id.asjelita.lessaddiction.LessAddictionApp
import id.asjelita.lessaddiction.domain.blocking.BlockInputs
import id.asjelita.lessaddiction.domain.blocking.BlockPolicy
import id.asjelita.lessaddiction.engine.widget.UsageWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Mesin blokir aplikasi.
 *
 * Hanya mendengarkan event "jendela berganti" untuk mengetahui nama paket aplikasi
 * yang baru dibuka. Tidak membaca isi layar (canRetrieveWindowContent = false),
 * tidak mengetik, dan tidak mengirim data ke mana pun.
 *
 * Aturan blokir (manual, Blokir Cepat, sesi fokus, jadwal) dihitung ulang dengan
 * jam terkini setiap kali aplikasi dibuka, dan diperiksa ulang tiap 5 detik untuk
 * aplikasi yang sedang terbuka saat jadwal/sesi dimulai.
 */
class BlockAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var inputs = BlockInputs()
    @Volatile private var essentials: Set<String> = emptySet()
    @Volatile private var foreground: String? = null
    @Volatile private var launchable: Set<String> = emptySet()
    private var launchableAt = 0L

    @Volatile private var lastWidget = 0L
    @Volatile private var lastPkg: String? = null
    @Volatile private var lastAt = 0L
    private lateinit var notifier: SessionNotifier
    private val power by lazy { getSystemService(POWER_SERVICE) as android.os.PowerManager }

    override fun onServiceConnected() {
        super.onServiceConnected()
        essentials = EssentialApps.get(this)
        notifier = SessionNotifier(this)
        val c = (application as LessAddictionApp).container

        scope.launch {
            c.blockingState.inputs.collect { inputs = it }
        }
        // Pemeriksaan berkala: sesi selesai, notifikasi hitung mundur, dan aplikasi yang sedang terbuka.
        scope.launch {
            while (isActive) {
                runCatching { tick() }
                delay(5_000)
            }
        }
    }

    private fun refreshLaunchable() {
        val now = SystemClock.elapsedRealtime()
        if (launchable.isNotEmpty() && now - launchableAt < 5 * 60_000) return
        launchableAt = now
        launchable = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
        ).mapNotNull { it.activityInfo?.packageName }.toSet() - essentials
    }

    private suspend fun tick() {
        val c = (application as LessAddictionApp).container
        refreshLaunchable()
        val state = BlockPolicy.evaluate(inputs, System.currentTimeMillis())
        state.expiredSessions.forEach { s ->
            c.focus.complete(s.id, s.plannedEndAt)
            notifier.sessionDone(s)
        }
        notifier.update(state.activeSession)
        c.usageHistory.backfill() // paling sering sekali per jam
        val nowMs = SystemClock.elapsedRealtime()
        if (power.isInteractive && nowMs - lastWidget > 10 * 60_000L) {
            lastWidget = nowMs
            UsageWidgetProvider.refreshAll(this)
        }

        // Layar mati: tidak perlu memeriksa aplikasi yang sedang terbuka.
        if (!power.isInteractive) return

        val fg = foreground ?: return
        if (fg in essentials || fg == packageName) return
        val source = state.sourceFor(fg, launchable) ?: return
        block(fg, source.name)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (isOverlayPackage(pkg)) return
        foreground = pkg
        if (pkg in essentials || pkg == packageName) return

        val source = BlockPolicy.evaluate(inputs, System.currentTimeMillis()).sourceFor(pkg, launchable) ?: return
        block(pkg, source.name)
    }

    private fun block(pkg: String, source: String) {
        val now = SystemClock.elapsedRealtime()
        if (pkg == lastPkg && now - lastAt < 1_500) return
        lastPkg = pkg
        lastAt = now
        foreground = null

        // Pindahkan aplikasi yang diblokir ke belakang, lalu tampilkan layar blokir.
        performGlobalAction(GLOBAL_ACTION_HOME)
        BlockActivity.show(this, pkg, source)

        val c = (application as LessAddictionApp).container
        scope.launch { runCatching { c.blocks.logBlock(pkg, source) } }
    }

    /** Jendela yang muncul di atas aplikasi lain (keyboard, panel notifikasi) tidak mengubah aplikasi aktif. */
    private fun isOverlayPackage(pkg: String): Boolean =
        pkg == "com.android.systemui" ||
            pkg.contains("inputmethod") ||
            pkg.contains("honeyboard") ||
            pkg.contains("keyboard")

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
