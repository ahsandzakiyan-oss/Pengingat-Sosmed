package id.asjelita.lessaddiction.engine.blocking

import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager

/**
 * Aplikasi yang TIDAK PERNAH diblokir: LessAddiction sendiri, layar utama,
 * telepon, panggilan darurat, dan pengaturan sistem.
 */
object EssentialApps {
    private val fixed = setOf(
        "com.android.settings",
        "com.android.systemui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.app.telephonyui",
        "com.sec.android.emergencylauncher",
        "com.samsung.android.emergency",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
    )

    fun get(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val launchers = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .mapNotNull { it.activityInfo?.packageName }
        val dialer = runCatching {
            (ctx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.defaultDialerPackage
        }.getOrNull()
        return buildSet {
            addAll(fixed)
            addAll(launchers)
            if (dialer != null) add(dialer)
            add(ctx.packageName)
        }
    }
}
