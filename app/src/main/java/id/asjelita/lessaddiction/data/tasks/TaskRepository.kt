package id.asjelita.lessaddiction.data.tasks

import android.content.Context
import id.asjelita.lessaddiction.data.db.AppDatabase
import id.asjelita.lessaddiction.data.db.TaskEntity
import id.asjelita.lessaddiction.engine.widget.TasksWidgetProvider
import kotlinx.coroutines.flow.Flow

/** Pengingat tugas yang ditulis pengguna. Setiap perubahan ikut memperbarui widget. */
class TaskRepository(private val ctx: Context, private val db: AppDatabase) {

    val all: Flow<List<TaskEntity>> = db.tasks().observeAll()

    suspend fun open(): List<TaskEntity> = db.tasks().open()

    suspend fun add(text: String): Boolean {
        val t = text.trim().take(MAX_LEN)
        if (t.isEmpty()) return false
        db.tasks().insert(TaskEntity(text = t, createdAt = System.currentTimeMillis()))
        changed()
        return true
    }

    suspend fun edit(id: Long, text: String) {
        val t = text.trim().take(MAX_LEN)
        if (t.isEmpty()) return
        db.tasks().setText(id, t)
        changed()
    }

    suspend fun setDone(id: Long, done: Boolean) {
        db.tasks().setDone(id, done, if (done) System.currentTimeMillis() else null)
        changed()
    }

    suspend fun delete(id: Long) {
        db.tasks().delete(id)
        changed()
    }

    suspend fun clearDone() {
        db.tasks().clearDone()
        changed()
    }

    private fun changed() = TasksWidgetProvider.refreshAll(ctx)

    companion object {
        const val MAX_LEN = 120
    }
}
