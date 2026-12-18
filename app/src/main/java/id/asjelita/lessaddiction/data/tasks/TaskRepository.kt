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

    suspend fun add(text: String, audioFile: String? = null, audioMs: Long = 0): Boolean {
        val t = text.trim().take(MAX_LEN)
        if (t.isEmpty()) return false
        val audio = audioFile?.takeIf { VoiceNotes.isSafeName(it) }
        db.tasks().insert(TaskEntity(text = t, createdAt = System.currentTimeMillis(), audioFile = audio, audioMs = if (audio != null) audioMs else 0))
        changed()
        return true
    }

    suspend fun edit(id: Long, text: String) {
        val t = text.trim().take(MAX_LEN)
        if (t.isEmpty()) return
        db.tasks().setText(id, t)
        changed()
    }

    /** Tugas yang selesai: pesan suaranya langsung dihapus. */
    suspend fun setDone(id: Long, done: Boolean) {
        if (done) removeAudio(id)
        db.tasks().setDone(id, done, if (done) System.currentTimeMillis() else null)
        changed()
    }

    /** Hapus tugas beserta pesan suaranya. */
    suspend fun delete(id: Long) {
        removeAudio(id)
        db.tasks().delete(id)
        changed()
    }

    suspend fun clearDone() {
        db.tasks().doneAudioFiles().forEach { VoiceNotes.delete(ctx, it) }
        db.tasks().clearDone()
        changed()
    }

    /** Hapus file pesan suara yang tidak lagi dipakai tugas mana pun (mis. setelah pemulihan cadangan). */
    suspend fun cleanupVoiceNotes() {
        runCatching { VoiceNotes.cleanup(ctx, db.tasks().audioFiles().toSet()) }
    }

    private suspend fun removeAudio(id: Long) {
        val t = db.tasks().get(id) ?: return
        if (t.audioFile != null) {
            VoiceNotes.delete(ctx, t.audioFile)
            db.tasks().clearAudio(id)
        }
    }

    private fun changed() = TasksWidgetProvider.refreshAll(ctx)

    companion object {
        const val MAX_LEN = 120

        /** Teks tugas untuk widget, pop-up, dan layar blokir; ditandai 🎙 bila ada pesan suara. */
        fun label(t: TaskEntity): String = if (t.audioFile != null) "\uD83C\uDF99 " + t.text else t.text
    }
}
