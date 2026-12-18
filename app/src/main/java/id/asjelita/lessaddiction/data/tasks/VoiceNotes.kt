package id.asjelita.lessaddiction.data.tasks

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

/**
 * File pesan suara untuk Pengingat tugas. Disimpan di folder pribadi aplikasi (files/voice),
 * tidak bisa dibuka aplikasi lain, dan dihapus saat tugasnya selesai atau dihapus.
 */
object VoiceNotes {
    private const val DIR = "voice"
    private val NAME = Regex("""^vn_\d{1,19}\.m4a$""")

    /** Rekaman yang belum dipasang ke tugas tidak dihapus selama 10 menit (mungkin masih dipakai di layar). */
    const val GRACE_MS = 10L * 60 * 1000
    const val MAX_MS = 5 * 60 * 1000
    const val MIN_MS = 700L

    fun isSafeName(name: String?): Boolean = name != null && NAME.matches(name)

    fun dir(ctx: Context): File = File(ctx.filesDir, DIR).apply { mkdirs() }

    fun file(ctx: Context, name: String): File? = if (isSafeName(name)) File(dir(ctx), name) else null

    fun newFile(ctx: Context): File = File(dir(ctx), "vn_${System.currentTimeMillis()}.m4a")

    fun delete(ctx: Context, name: String?) {
        if (name == null) return
        file(ctx, name)?.delete()
    }

    /**
     * File yang boleh dihapus: tidak dipakai tugas mana pun dan bukan rekaman baru.
     * [files] = (nama, waktu diubah).
     */
    fun orphans(files: List<Pair<String, Long>>, referenced: Set<String>, now: Long, graceMs: Long = GRACE_MS): List<String> =
        files.filter { (name, modified) -> name !in referenced && now - modified >= graceMs }.map { it.first }

    fun cleanup(ctx: Context, referenced: Set<String>) {
        val files = dir(ctx).listFiles().orEmpty().map { it.name to it.lastModified() }
        orphans(files, referenced, System.currentTimeMillis()).forEach { File(dir(ctx), it).delete() }
    }

    fun formatMs(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }
}

/** Perekam pesan suara (AAC, mono). Maksimal 5 menit per rekaman. */
class VoiceRecorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val isRecording: Boolean get() = rec != null

    /** [onMaxReached] dipanggil bila durasi maksimal tercapai; panggil [stop] setelahnya. */
    fun start(onMaxReached: () -> Unit): Boolean {
        if (rec != null) return true
        val f = VoiceNotes.newFile(ctx)
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(64_000)
            r.setMaxDuration(VoiceNotes.MAX_MS)
            r.setOutputFile(f.absolutePath)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onMaxReached()
            }
            r.prepare()
            r.start()
            rec = r
            file = f
            startedAt = SystemClock.elapsedRealtime()
            true
        } catch (e: Exception) {
            runCatching { r.release() }
            f.delete()
            false
        }
    }

    /** Selesai merekam. Hasil: (nama file, durasi ms), atau null bila gagal atau terlalu pendek. */
    fun stop(): Pair<String, Long>? {
        val r = rec ?: return null
        val f = file
        val ms = (SystemClock.elapsedRealtime() - startedAt).coerceAtMost(VoiceNotes.MAX_MS.toLong())
        runCatching { r.stop() }
        runCatching { r.release() }
        rec = null
        file = null
        if (f == null) return null
        if (ms < VoiceNotes.MIN_MS || !f.exists() || f.length() < 512) {
            f.delete()
            return null
        }
        return f.name to ms
    }

    fun cancel() {
        val f = file
        stop()
        f?.delete()
    }
}

/** Pemutar pesan suara: satu rekaman pada satu waktu. */
class VoicePlayer(private val ctx: Context) {
    private var player: MediaPlayer? = null

    fun play(name: String, onDone: () -> Unit): Boolean {
        stop()
        val f = VoiceNotes.file(ctx, name) ?: return false
        if (!f.exists()) return false
        val p = MediaPlayer()
        return try {
            p.setDataSource(f.absolutePath)
            p.setOnCompletionListener {
                stop()
                onDone()
            }
            p.prepare()
            p.start()
            player = p
            true
        } catch (e: Exception) {
            runCatching { p.release() }
            false
        }
    }

    fun stop() {
        player?.let { p ->
            runCatching { p.stop() }
            runCatching { p.release() }
        }
        player = null
    }
}
