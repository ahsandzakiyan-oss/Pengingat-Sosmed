package id.asjelita.lessaddiction.engine.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import id.asjelita.lessaddiction.LessAddictionApp
import id.asjelita.lessaddiction.MainActivity
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.domain.model.AppUsage
import id.asjelita.lessaddiction.engine.analytics.Durations
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget layar utama: 7 aplikasi yang paling lama dibuka hari ini.
 *  - Tulisan besar: waktu aplikasi yang dipilih (batangnya berwarna penuh).
 *  - Tulisan abu-abu: total waktu layar hari ini.
 *  - Ketuk batang atau ikon untuk memilih aplikasi lain.
 * Tanpa latar belakang. Data dari Akses penggunaan Android, dihitung di HP.
 */
class UsageWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        renderAsync(context, ids)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        renderAsync(context, intArrayOf(id))
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        ids.forEach { prefs.remove("sel_$it") }
        prefs.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_SELECT) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            val index = intent.getIntExtra(EXTRA_INDEX, 0)
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("sel_$id", index).apply()
                renderAsync(context, intArrayOf(id))
            }
            return
        }
        super.onReceive(context, intent)
    }

    private fun renderAsync(context: Context, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                render(context.applicationContext, ids)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_SELECT = "id.asjelita.lessaddiction.widget.SELECT"
        private const val EXTRA_INDEX = "index"
        private const val PREFS = "widget"
        private const val SLOTS = 7

        /** Perbarui semua widget yang terpasang (dipanggil aplikasi dan layanan secara berkala). */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, UsageWidgetProvider::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, UsageWidgetProvider::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }

        suspend fun render(ctx: Context, ids: IntArray) {
            val manager = AppWidgetManager.getInstance(ctx) ?: return
            val c = (ctx as LessAddictionApp).container
            val settings = c.settings.current()
            val dark = settings.widgetDarkText
            val textColor = if (dark) Color.parseColor("#0A0A0A") else Color.WHITE
            val mutedText = if (dark) Color.parseColor("#757575") else Color.parseColor("#D0D0D0")
            val barMuted = if (dark) Color.parseColor("#A3A3A3") else Color.parseColor("#8C8C8C")

            val access = c.usageReader.hasAccess()
            val snap = if (access) c.usageReader.readToday(settings.socialApps) else null
            val top: List<AppUsage> = snap?.apps?.take(SLOTS).orEmpty()
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

            for (id in ids) {
                val views = RemoteViews(ctx.packageName, R.layout.widget_usage)
                views.setTextColor(R.id.widget_title, textColor)
                views.setTextColor(R.id.widget_total, mutedText)
                views.setTextColor(R.id.widget_message, mutedText)
                views.setOnClickPendingIntent(R.id.widget_title, openApp(ctx))
                views.setOnClickPendingIntent(R.id.widget_total, openApp(ctx))

                if (!access || top.isEmpty()) {
                    views.setTextViewText(R.id.widget_title, "—")
                    views.setTextViewText(R.id.widget_total, if (snap != null) Durations.format(ctx.resources, snap.screenTimeMs) else "")
                    views.setViewVisibility(R.id.widget_message, View.VISIBLE)
                    views.setTextViewText(
                        R.id.widget_message,
                        ctx.getString(if (!access) R.string.widget_need_access else R.string.insights_no_data),
                    )
                    views.setOnClickPendingIntent(R.id.widget_message, openApp(ctx))
                    for (i in 0 until SLOTS) {
                        views.setViewVisibility(barId(i), View.INVISIBLE)
                        views.setViewVisibility(cellId(i), View.INVISIBLE)
                    }
                    manager.updateAppWidget(id, views)
                    continue
                }
                views.setViewVisibility(R.id.widget_message, View.GONE)

                val selected = prefs.getInt("sel_$id", 0).coerceIn(0, top.lastIndex)
                views.setTextViewText(R.id.widget_title, Durations.format(ctx.resources, top[selected].durationMs))
                views.setTextViewText(R.id.widget_total, Durations.format(ctx.resources, snap!!.screenTimeMs))

                // Ukuran batang mengikuti ukuran widget, supaya tidak gepeng.
                val options = manager.getAppWidgetOptions(id)
                val wDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 280
                val hDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 200
                val colW = px(ctx, ((wDp - 24f) / SLOTS).coerceAtLeast(24f))
                val chartH = px(ctx, (hDp - 140f).coerceIn(48f, 260f))
                val max = top.maxOf { it.durationMs }.coerceAtLeast(1L)

                for (i in 0 until SLOTS) {
                    val app = top.getOrNull(i)
                    if (app == null) {
                        views.setViewVisibility(barId(i), View.INVISIBLE)
                        views.setViewVisibility(cellId(i), View.INVISIBLE)
                        continue
                    }
                    views.setViewVisibility(barId(i), View.VISIBLE)
                    views.setViewVisibility(cellId(i), View.VISIBLE)
                    val color = if (i == selected) textColor else barMuted
                    views.setImageViewBitmap(barId(i), barBitmap(ctx, colW, chartH, app.durationMs.toFloat() / max, color))
                    iconBitmap(ctx, app.packageName)?.let { views.setImageViewBitmap(iconId(i), it) }
                    val desc = "${app.label}: ${Durations.format(ctx.resources, app.durationMs)}"
                    views.setContentDescription(barId(i), desc)
                    views.setContentDescription(cellId(i), desc)
                    val select = selectIntent(ctx, id, i)
                    views.setOnClickPendingIntent(barId(i), select)
                    views.setOnClickPendingIntent(cellId(i), select)
                }
                manager.updateAppWidget(id, views)
            }
        }

        private fun barBitmap(ctx: Context, w: Int, h: Int, fraction: Float, color: Int): Bitmap {
            val bmp = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val barW = w * 0.62f
            val left = (w - barW) / 2
            val barH = (h * fraction.coerceIn(0f, 1f)).coerceAtLeast(if (fraction > 0f) px(ctx, 3f).toFloat() else 0f)
            if (barH > 0f) {
                val r = minOf(px(ctx, 6f).toFloat(), barW / 2)
                val path = Path().apply {
                    addRoundRect(
                        RectF(left, h - barH, left + barW, h.toFloat()),
                        floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), // atas membulat, bawah rata
                        Path.Direction.CW,
                    )
                }
                canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
            }
            return bmp
        }

        private fun iconBitmap(ctx: Context, pkg: String): Bitmap? = runCatching {
            val size = px(ctx, 28f)
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(size, size)
        }.getOrNull()

        private fun selectIntent(ctx: Context, widgetId: Int, index: Int): PendingIntent = PendingIntent.getBroadcast(
            ctx,
            widgetId * 10 + index,
            Intent(ctx, UsageWidgetProvider::class.java)
                .setAction(ACTION_SELECT)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .putExtra(EXTRA_INDEX, index),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
            ctx, 2,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun px(ctx: Context, dp: Float): Int =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, ctx.resources.displayMetrics).toInt()

        private fun barId(i: Int) = BARS[i]
        private fun cellId(i: Int) = CELLS[i]
        private fun iconId(i: Int) = ICONS[i]

        private val BARS = intArrayOf(R.id.bar0, R.id.bar1, R.id.bar2, R.id.bar3, R.id.bar4, R.id.bar5, R.id.bar6)
        private val CELLS = intArrayOf(R.id.cell0, R.id.cell1, R.id.cell2, R.id.cell3, R.id.cell4, R.id.cell5, R.id.cell6)
        private val ICONS = intArrayOf(R.id.icon0, R.id.icon1, R.id.icon2, R.id.icon3, R.id.icon4, R.id.icon5, R.id.icon6)
    }
}
