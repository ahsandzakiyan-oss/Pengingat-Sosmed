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
import android.widget.Toast
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.blocking.BlockPolicy
import id.asjelita.lessaddiction.domain.shorts.ShortPlatform
import id.asjelita.lessaddiction.domain.discipline.IntentionGate
import id.asjelita.lessaddiction.engine.discipline.IntentionActivity
import id.asjelita.lessaddiction.engine.discipline.IntentionPasses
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
    @Volatile private var shortPlatforms: Set<ShortPlatform> = emptySet()
    private val lastShortCheck = HashMap<String, Long>()
    private var lastShortAction = 0L
    private var lastShortToast = 0L
    @Volatile private var lastPkg: String? = null
    @Volatile private var intentionOn = false
    @Volatile private var intentionTargets: Set<String> = emptySet()
    @Volatile private var lastIntentPkg: String? = null
    @Volatile private var lastIntentAt = 0L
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
        scope.launch {
            c.settings.settings.collect {
                shortPlatforms = ShortPlatform.parse(it.shortBlock)
                intentionOn = it.intentionEnabled
                intentionTargets = it.socialApps
            }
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
        val source = state.sourceFor(fg, launchable)
        if (source != null) {
            block(fg, source.name)
            return
        }
        // Waktu yang dipilih di "Tanya niat" habis saat aplikasi masih dipakai.
        askIntention(fg, continuing = true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (isOverlayPackage(pkg)) return
            val previous = foreground
            foreground = pkg
            if (pkg in essentials || pkg == packageName) return
            val source = BlockPolicy.evaluate(inputs, System.currentTimeMillis()).sourceFor(pkg, launchable)
            if (source != null) {
                block(pkg, source.name)
                return
            }
            if (askIntention(pkg, continuing = previous == pkg)) return
        }
        checkShorts(pkg)
    }

    /**
     * Short blocker: hanya untuk aplikasi yang dinyalakan pengguna (YouTube, Instagram, TikTok).
     * Yang diperiksa hanya ada/tidaknya elemen pemutar Shorts/Reels (berdasarkan ID elemen);
     * teks, pesan, dan isi video tidak dibaca. Tidak ada yang disimpan atau dikirim.
     */
    private fun checkShorts(pkg: String) {
        val platform = ShortPlatform.forPackage(pkg, shortPlatforms) ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastShortAction < 1_200) return
        if (now - (lastShortCheck[pkg] ?: 0L) < 350) return // batasi pemeriksaan supaya hemat baterai
        lastShortCheck[pkg] = now

        val visible = if (platform.wholeApp) {
            emptySet()
        } else {
            val root = rootInActiveWindow ?: return
            if (root.packageName?.toString() != pkg) return
            ShortPlatform.idsToCheck(platform).filter { id ->
                root.findAccessibilityNodeInfosByViewId(id).any { it.isVisibleToUser }
            }.toSet()
        }
        if (!ShortPlatform.shouldBlock(platform, visible)) return

        lastShortAction = now
        performGlobalAction(if (platform.wholeApp) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        if (now - lastShortToast > 8_000) {
            lastShortToast = now
            Toast.makeText(this, getString(R.string.shorts_toast, platform.label), Toast.LENGTH_SHORT).show()
        }
        val c = (application as LessAddictionApp).container
        scope.launch { runCatching { c.blocks.logBlock(pkg, "SHORTS") } }
    }

    /**
     * Tanya niat: sebelum aplikasi sosmed terbuka, tampilkan jeda napas dan pertanyaan "mau ngapain?".
     * Hanya untuk aplikasi sosmed yang dipilih di Pengaturan, dan hanya bila fitur ini dinyalakan.
     */
    private fun askIntention(pkg: String, continuing: Boolean): Boolean {
        val now = System.currentTimeMillis()
        val prompt = IntentionGate.decide(pkg, intentionOn, intentionTargets, IntentionPasses.get(pkg), now, continuing) ?: return false
        val t = SystemClock.elapsedRealtime()
        if (pkg == lastIntentPkg && t - lastIntentAt < 2_000) return true
        lastIntentPkg = pkg
        lastIntentAt = t
        foreground = null
        // Pindahkan aplikasi ke belakang (video berhenti), lalu tampilkan pertanyaan.
        performGlobalAction(GLOBAL_ACTION_HOME)
        IntentionActivity.show(this, pkg, prompt)
        return true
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
