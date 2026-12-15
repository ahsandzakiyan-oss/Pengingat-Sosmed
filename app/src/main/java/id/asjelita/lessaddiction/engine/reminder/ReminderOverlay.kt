package id.asjelita.lessaddiction.engine.reminder

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import id.asjelita.lessaddiction.MainActivity
import id.asjelita.lessaddiction.R

/**
 * Pengingat yang tampil langsung di atas aplikasi yang sedang dipakai
 * (izin "Tampil di atas aplikasi lain" / SYSTEM_ALERT_WINDOW).
 *
 * Ini hanya pengingat: setelah "Mengerti" ditekan, aplikasi tetap bisa dipakai.
 * Semua pemanggilan harus dari main thread.
 */
class ReminderOverlay(private val ctx: Context) {

    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var view: View? = null

    /** Paket aplikasi yang sedang ditimpa overlay (untuk menutup otomatis bila pengguna pindah aplikasi). */
    var shownFor: String? = null
        private set

    val isShowing: Boolean get() = view != null

    fun permitted(): Boolean = Settings.canDrawOverlays(ctx)

    /** Jangan tampil saat ada panggilan telepon atau suara komunikasi berlangsung. */
    fun inCall(): Boolean {
        val mode = ctx.getSystemService(AudioManager::class.java)?.mode ?: return false
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE
    }

    /** Menampilkan overlay. Mengembalikan false bila tidak boleh/tidak bisa (pemanggil lalu memakai notifikasi). */
    fun show(
        pkg: String,
        title: String,
        subtitle: String,
        message: String,
        meta: String,
        tasks: List<String> = emptyList(),
        openTasks: Int = 0,
        selfMessage: String? = null,
    ): Boolean {
        if (isShowing) return true // cegah overlay ganda
        if (wm == null || !permitted() || inCall()) return false

        val root = FrameLayout(ctx).apply {
            setBackgroundColor(Color.argb(150, 0, 0, 0))
            isClickable = true // tahan sentuhan di luar kartu
            alpha = 0f
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0A0A0A"))
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), Color.parseColor("#2E2E2E"))
            }
            setPadding(dp(24), dp(22), dp(24), dp(22))
            isClickable = true
        }

        // Merek
        val brand = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(ctx).apply {
                setImageResource(R.drawable.ic_stat)
                setColorFilter(Color.WHITE)
            }, LinearLayout.LayoutParams(dp(18), dp(18)))
            addView(text(ctx.getString(R.string.app_name), 13f, "#A3A3A3", bold = true).apply {
                letterSpacing = 0.06f
                setPadding(dp(8), 0, 0, 0)
            })
        }
        card.addView(brand)
        card.addView(space(18))
        card.addView(text(title, 28f, "#FFFFFF", bold = true))
        card.addView(space(4))
        card.addView(text(subtitle, 16f, "#A3A3A3"))
        card.addView(space(16))
        card.addView(text(message, 15f, "#E5E5E5").apply { setLineSpacing(dp(3).toFloat(), 1f) })
        card.addView(space(10))
        card.addView(text(meta, 13f, "#A3A3A3"))

        // Pesan yang ditulis pengguna untuk dirinya sendiri
        if (selfMessage != null) {
            card.addView(space(16))
            card.addView(text(ctx.getString(R.string.self_msg_from_you), 13f, "#A3A3A3", bold = true))
            card.addView(space(6))
            card.addView(text("“$selfMessage”", 17f, "#FFFFFF", bold = true).apply { setLineSpacing(dp(2).toFloat(), 1f) })
        }

        // Pengingat tugas yang ditulis pengguna
        if (tasks.isNotEmpty()) {
            card.addView(space(16))
            card.addView(View(ctx).apply {
                setBackgroundColor(Color.parseColor("#2E2E2E"))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
            })
            card.addView(space(14))
            card.addView(text(ctx.getString(R.string.tasks_still, openTasks), 15f, "#FFFFFF", bold = true))
            tasks.forEach { t ->
                card.addView(space(6))
                card.addView(text("○  $t", 15f, "#E5E5E5").apply { maxLines = 2 })
            }
            val more = openTasks - tasks.size
            if (more > 0) {
                card.addView(space(6))
                card.addView(text(ctx.getString(R.string.tasks_more, more), 13f, "#A3A3A3"))
            }
        }
        card.addView(space(22))

        val button = text(ctx.getString(R.string.overlay_got_it), 16f, "#0A0A0A", bold = true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
            }
            isClickable = true
            isFocusable = true
            contentDescription = ctx.getString(R.string.overlay_got_it)
            setOnClickListener { dismiss() }
        }
        card.addView(button, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)))
        if (tasks.isNotEmpty()) {
            card.addView(space(10))
            val view = text(ctx.getString(R.string.tasks_view), 15f, "#FFFFFF", bold = true).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), Color.parseColor("#2E2E2E"))
                }
                isClickable = true
                setOnClickListener {
                    dismiss()
                    runCatching {
                        ctx.startActivity(
                            Intent(ctx, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_OPEN, MainActivity.ROUTE_TASKS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        )
                    }
                }
            }
            card.addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))
        }

        val width = minOf(ctx.resources.displayMetrics.widthPixels - dp(48), dp(380))
        root.addView(card, FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.CENTER }

        return try {
            wm.addView(root, lp)
            view = root
            shownFor = pkg
            root.animate().alpha(1f).setDuration(180).start()
            true
        } catch (e: Exception) {
            // Mis. izin dicabut di tengah jalan atau sistem menolak overlay di layar ini.
            view = null
            shownFor = null
            false
        }
    }

    fun dismiss() {
        val v = view ?: return
        view = null
        shownFor = null
        runCatching { wm?.removeView(v) }
    }

    private fun text(s: String, sp: Float, color: String, bold: Boolean = false) = TextView(ctx).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(Color.parseColor(color))
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private fun space(h: Int) = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(h))
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()
}
