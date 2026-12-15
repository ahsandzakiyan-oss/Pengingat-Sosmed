package id.asjelita.lessaddiction.engine.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import id.asjelita.lessaddiction.LessAddictionApp
import id.asjelita.lessaddiction.MainActivity
import id.asjelita.lessaddiction.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget rutinitas harian: kebiasaan hari ini, tanpa latar belakang (putih dan abu-abu).
 * Ketuk lingkaran untuk mencentang atau membatalkan; ketuk judul atau teks untuk membuka tab Disiplin.
 */
class RoutineWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = renderAsync(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) = renderAsync(context)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TOGGLE) {
            val habitId = intent.getLongExtra(EXTRA_HABIT, -1)
            if (habitId > 0) {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                    try {
                        // DisciplineRepository memanggil refreshAll setelah perubahan.
                        (context.applicationContext as LessAddictionApp).container.discipline.toggleHabitToday(habitId)
                    } finally {
                        pending.finish()
                    }
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    private fun renderAsync(context: Context) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                render(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_TOGGLE = "id.asjelita.lessaddiction.widget.HABIT_TOGGLE"
        private const val EXTRA_HABIT = "habit"
        private const val MAX_ROWS = 6

        private val ROWS = intArrayOf(R.id.habit_row0, R.id.habit_row1, R.id.habit_row2, R.id.habit_row3, R.id.habit_row4, R.id.habit_row5)
        private val CHECKS = intArrayOf(R.id.habit_check0, R.id.habit_check1, R.id.habit_check2, R.id.habit_check3, R.id.habit_check4, R.id.habit_check5)
        private val TEXTS = intArrayOf(R.id.habit_text0, R.id.habit_text1, R.id.habit_text2, R.id.habit_text3, R.id.habit_text4, R.id.habit_text5)

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, RoutineWidgetProvider::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, RoutineWidgetProvider::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }

        suspend fun render(ctx: Context) {
            val manager = AppWidgetManager.getInstance(ctx) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(ctx, RoutineWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val habits = (ctx as LessAddictionApp).container.discipline.habitsToday()
            val doneCount = habits.count { it.done }

            for (id in ids) {
                val views = RemoteViews(ctx.packageName, R.layout.widget_routine)
                val open = openDiscipline(ctx, id)
                views.setOnClickPendingIntent(R.id.routine_title, open)
                views.setOnClickPendingIntent(R.id.routine_count, open)
                views.setOnClickPendingIntent(R.id.routine_empty, open)
                views.setTextViewText(
                    R.id.routine_count,
                    when {
                        habits.isEmpty() -> ""
                        doneCount == habits.size -> ctx.getString(R.string.routine_all_done)
                        else -> ctx.getString(R.string.routine_progress, doneCount, habits.size)
                    },
                )
                views.setViewVisibility(R.id.routine_empty, if (habits.isEmpty()) View.VISIBLE else View.GONE)

                val hDp = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 180
                val rows = ((hDp - 80) / 34).coerceIn(1, MAX_ROWS)
                // Yang belum selesai ditampilkan lebih dulu.
                val shown = habits.sortedBy { it.done }.take(rows)
                for (i in 0 until MAX_ROWS) {
                    val h = shown.getOrNull(i)
                    if (h == null) {
                        views.setViewVisibility(ROWS[i], View.GONE)
                        continue
                    }
                    views.setViewVisibility(ROWS[i], View.VISIBLE)
                    views.setTextViewText(TEXTS[i], h.habit.name)
                    views.setTextColor(TEXTS[i], if (h.done) 0xFFA3A3A3.toInt() else 0xFFFFFFFF.toInt())
                    views.setImageViewResource(CHECKS[i], if (h.done) R.drawable.ic_check_filled else R.drawable.ic_circle)
                    views.setOnClickPendingIntent(TEXTS[i], open)
                    views.setOnClickPendingIntent(CHECKS[i], toggleIntent(ctx, h.habit.id))
                    views.setContentDescription(
                        CHECKS[i],
                        ctx.getString(if (h.done) R.string.routine_mark_undone else R.string.routine_mark_done) + ": " + h.habit.name,
                    )
                }
                val more = habits.size - shown.size
                if (more > 0) {
                    views.setViewVisibility(R.id.routine_more, View.VISIBLE)
                    views.setTextViewText(R.id.routine_more, ctx.getString(R.string.tasks_more, more))
                    views.setOnClickPendingIntent(R.id.routine_more, open)
                } else {
                    views.setViewVisibility(R.id.routine_more, View.GONE)
                }
                manager.updateAppWidget(id, views)
            }
        }

        private fun toggleIntent(ctx: Context, habitId: Long): PendingIntent = PendingIntent.getBroadcast(
            ctx,
            (habitId % 100_000).toInt() + 200_000,
            Intent(ctx, RoutineWidgetProvider::class.java).setAction(ACTION_TOGGLE).putExtra(EXTRA_HABIT, habitId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun openDiscipline(ctx: Context, widgetId: Int): PendingIntent = PendingIntent.getActivity(
            ctx,
            3000 + widgetId,
            Intent(ctx, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN, MainActivity.ROUTE_DISCIPLINE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
