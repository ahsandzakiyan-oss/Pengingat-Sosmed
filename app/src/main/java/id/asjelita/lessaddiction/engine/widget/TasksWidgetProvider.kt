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
import id.asjelita.lessaddiction.data.tasks.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget pengingat tugas: daftar tugas yang belum selesai, tanpa latar belakang.
 * Ketuk lingkaran untuk menandai selesai; ketuk teks atau judul untuk membuka daftar; "+" untuk menambah.
 * Jumlah baris menyesuaikan tinggi widget (maksimal 6).
 */
class TasksWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = renderAsync(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) = renderAsync(context)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_DONE) {
            val taskId = intent.getLongExtra(EXTRA_TASK, -1)
            if (taskId > 0) {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                    try {
                        // TaskRepository memanggil refreshAll setelah perubahan.
                        (context.applicationContext as LessAddictionApp).container.tasks.setDone(taskId, true)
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
        private const val ACTION_DONE = "id.asjelita.lessaddiction.widget.TASK_DONE"
        private const val EXTRA_TASK = "task"
        private const val MAX_ROWS = 6

        private val ROWS = intArrayOf(R.id.task_row0, R.id.task_row1, R.id.task_row2, R.id.task_row3, R.id.task_row4, R.id.task_row5)
        private val CHECKS = intArrayOf(R.id.task_check0, R.id.task_check1, R.id.task_check2, R.id.task_check3, R.id.task_check4, R.id.task_check5)
        private val TEXTS = intArrayOf(R.id.task_text0, R.id.task_text1, R.id.task_text2, R.id.task_text3, R.id.task_text4, R.id.task_text5)

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TasksWidgetProvider::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, TasksWidgetProvider::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }

        suspend fun render(ctx: Context) {
            val manager = AppWidgetManager.getInstance(ctx) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(ctx, TasksWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val open = (ctx as LessAddictionApp).container.tasks.open()

            for (id in ids) {
                val views = RemoteViews(ctx.packageName, R.layout.widget_tasks)
                val openList = openTasks(ctx, id)
                views.setOnClickPendingIntent(R.id.tasks_title, openList)
                views.setOnClickPendingIntent(R.id.tasks_count, openList)
                views.setOnClickPendingIntent(R.id.tasks_add, openList)
                views.setTextViewText(
                    R.id.tasks_count,
                    if (open.isEmpty()) ctx.getString(R.string.widget_tasks_all_done) else ctx.getString(R.string.tasks_still, open.size).trimEnd(':'),
                )

                // Jumlah baris sesuai tinggi widget.
                val hDp = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 180
                val rows = ((hDp - 80) / 34).coerceIn(1, MAX_ROWS)
                val shown = open.take(rows)
                for (i in 0 until MAX_ROWS) {
                    val t = shown.getOrNull(i)
                    if (t == null) {
                        views.setViewVisibility(ROWS[i], View.GONE)
                        continue
                    }
                    views.setViewVisibility(ROWS[i], View.VISIBLE)
                    views.setTextViewText(TEXTS[i], TaskRepository.label(t))
                    views.setOnClickPendingIntent(TEXTS[i], openList)
                    views.setOnClickPendingIntent(CHECKS[i], doneIntent(ctx, t.id))
                    views.setContentDescription(CHECKS[i], ctx.getString(R.string.tasks_mark_done) + ": " + t.text)
                }
                val more = open.size - shown.size
                if (more > 0) {
                    views.setViewVisibility(R.id.tasks_more, View.VISIBLE)
                    views.setTextViewText(R.id.tasks_more, ctx.getString(R.string.tasks_more, more))
                    views.setOnClickPendingIntent(R.id.tasks_more, openList)
                } else {
                    views.setViewVisibility(R.id.tasks_more, View.GONE)
                }
                manager.updateAppWidget(id, views)
            }
        }

        private fun doneIntent(ctx: Context, taskId: Long): PendingIntent = PendingIntent.getBroadcast(
            ctx,
            (taskId % Int.MAX_VALUE).toInt(),
            Intent(ctx, TasksWidgetProvider::class.java).setAction(ACTION_DONE).putExtra(EXTRA_TASK, taskId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun openTasks(ctx: Context, widgetId: Int): PendingIntent = PendingIntent.getActivity(
            ctx,
            1000 + widgetId,
            Intent(ctx, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN, MainActivity.ROUTE_TASKS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
