package id.asjelita.lessaddiction.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.BuildConfigInfo
import id.asjelita.lessaddiction.data.db.AllowlistEntity
import id.asjelita.lessaddiction.data.db.AllowlistAppEntity
import id.asjelita.lessaddiction.data.db.BlockedAppEntity
import id.asjelita.lessaddiction.data.db.BlockedWebsiteEntity
import id.asjelita.lessaddiction.data.db.ScheduleEntity
import id.asjelita.lessaddiction.data.db.TargetKind
import id.asjelita.lessaddiction.domain.model.ThemeMode
import id.asjelita.lessaddiction.engine.reminder.ReminderService
import id.asjelita.lessaddiction.engine.vpn.DnsVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class LocalBackup(val file: File, val createdAt: Long)

class BackupRepository(private val ctx: Context, private val c: AppContainer) {

    private val dir: File get() = File(ctx.filesDir, "backups").apply { mkdirs() }

    /** Mengambil konfigurasi saat ini (tanpa riwayat pemakaian atau sesi). */
    suspend fun snapshot(): BackupData = withContext(Dispatchers.IO) {
        val s = c.settings.current()
        val db = c.database
        val lists = db.allowlists().observeAll().first()
        val listName = lists.associate { it.list.id to it.list.name }
        BackupData(
            createdAt = System.currentTimeMillis(),
            appVersion = BuildConfigInfo.versionName(ctx),
            settings = BackupSettings(
                theme = s.themeMode.name,
                reminderEnabled = s.reminderEnabled,
                reminderIntervalMin = s.reminderIntervalMin,
                dailyLimitMin = s.dailyLimitMin,
                socialApps = s.socialApps,
                reminderOverlay = s.reminderOverlay,
                shortBlock = s.shortBlock,
                intentionEnabled = s.intentionEnabled,
                intentionPauseSec = s.intentionPauseSec,
                planReminderEnabled = s.planReminderEnabled,
                planReminderMinute = s.planReminderMinute,
            ),
            habits = db.discipline().habits().map { it.name },
            selfMessages = db.discipline().messages().map { it.text },
            apps = db.blockedApps().observeAll().first().map { BackupApp(it.packageName, it.label, it.enabled) },
            sites = db.websites().observeAll().first().map { BackupSite(it.domain, it.category, it.enabled) },
            allowlists = lists.map { l -> BackupAllowlist(l.list.name, l.apps.map { it.packageName }.toSet()) },
            tasks = db.tasks().observeAll().first().map { BackupTask(it.text, it.done) },
            schedules = db.schedules().observeAll().first().map { d ->
                BackupSchedule(
                    name = d.schedule.name,
                    startMinute = d.schedule.startMinute,
                    endMinute = d.schedule.endMinute,
                    enabled = d.schedule.enabled,
                    days = d.days.map { it.dayOfWeek }.toSet(),
                    apps = d.targets.filter { it.kind == TargetKind.APP }.map { it.value }.toSet(),
                    sites = d.targets.filter { it.kind == TargetKind.WEBSITE }.map { it.value }.toSet(),
                    allowlistName = d.schedule.allowlistId?.let { listName[it] },
                )
            },
        )
    }

    /** Mengganti konfigurasi dengan isi cadangan, dalam satu transaksi (semua atau tidak sama sekali). */
    suspend fun restore(d: BackupData) = withContext(Dispatchers.IO) {
        val db = c.database
        val now = System.currentTimeMillis()
        val installed = { pkg: String -> c.usageReader.isInstalled(pkg) }
        db.withTransaction {
            db.schedules().clear()
            db.allowlists().clear()
            db.websites().clear()
            db.blockedApps().clear()

            db.blockedApps().upsert(
                d.apps.filter { installed(it.packageName) }.map { BlockedAppEntity(it.packageName, it.label, it.enabled, now) },
            )
            if (d.tasks.isNotEmpty()) {
                db.tasks().clear()
                d.tasks.forEachIndexed { i, t ->
                    db.tasks().insert(
                        id.asjelita.lessaddiction.data.db.TaskEntity(text = t.text, done = t.done, createdAt = now + i, doneAt = if (t.done) now else null),
                    )
                }
            }
            // Rutinitas dan pesan digabung (bukan diganti), supaya riwayat centang yang ada tetap aman.
            val dz = db.discipline()
            val haveHabits = dz.habits().map { it.name.lowercase() }.toMutableSet()
            var pos = dz.maxHabitPosition() + 1
            d.habits.forEach { name ->
                if (haveHabits.size < 12 && haveHabits.add(name.lowercase())) {
                    dz.insertHabit(id.asjelita.lessaddiction.data.db.HabitEntity(name = name, position = pos++, createdAt = now))
                }
            }
            val haveMsgs = dz.messages().map { it.text }.toMutableSet()
            d.selfMessages.forEach { text ->
                if (haveMsgs.size < 10 && haveMsgs.add(text)) {
                    dz.insertMessage(id.asjelita.lessaddiction.data.db.SelfMessageEntity(text = text, createdAt = now))
                }
            }
            d.sites.forEach { db.websites().insert(BlockedWebsiteEntity(domain = it.domain, category = it.category, enabled = it.enabled, addedAt = now)) }
            val listIds = HashMap<String, Long>()
            d.allowlists.forEach { l ->
                val id = db.allowlists().insert(AllowlistEntity(name = l.name, createdAt = now))
                db.allowlists().insertApps(l.apps.filter(installed).map { AllowlistAppEntity(id, it) })
                listIds[l.name] = id
            }
            d.schedules.forEach { s ->
                val allowId = s.allowlistName?.let { listIds[it] }
                db.schedules().save(
                    ScheduleEntity(
                        name = s.name,
                        startMinute = s.startMinute,
                        endMinute = s.endMinute,
                        enabled = s.enabled,
                        allowlistId = allowId,
                        createdAt = now,
                    ),
                    s.days,
                    if (allowId != null) emptySet() else s.apps.filter(installed).toSet(),
                    s.sites,
                )
            }
        }

        val st = d.settings
        c.settings.setTheme(runCatching { ThemeMode.valueOf(st.theme) }.getOrDefault(ThemeMode.DARK))
        c.settings.setInterval(st.reminderIntervalMin)
        c.settings.setDailyLimit(st.dailyLimitMin)
        c.settings.setReminderOverlay(st.reminderOverlay)
        c.settings.setSocialApps(st.socialApps)
        c.settings.setShortBlock(st.shortBlock)
        c.settings.setReminderEnabled(st.reminderEnabled)
        c.settings.setIntentionEnabled(st.intentionEnabled)
        c.settings.setIntentionPause(st.intentionPauseSec)
        c.settings.setPlanReminderMinute(st.planReminderMinute)
        c.settings.setPlanReminder(st.planReminderEnabled)
        // Demi keamanan, blokir manual dan blokir situs selalu dimulai dalam keadaan mati.
        c.settings.setBlockingActive(false)
        c.settings.setSiteBlocking(false)
        withContext(Dispatchers.Main) {
            id.asjelita.lessaddiction.engine.widget.TasksWidgetProvider.refreshAll(ctx)
            id.asjelita.lessaddiction.engine.widget.RoutineWidgetProvider.refreshAll(ctx)
            id.asjelita.lessaddiction.engine.discipline.PlanReminderReceiver.schedule(ctx, st.planReminderEnabled, st.planReminderMinute)
            DnsVpnService.sync(ctx, false)
            ReminderService.sync(ctx, st.reminderEnabled)
        }
    }

    // ---------- Cadangan lokal (di dalam aplikasi) ----------

    fun localBackups(): List<LocalBackup> =
        (dir.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray())
            .map { LocalBackup(it, it.lastModified()) }
            .sortedByDescending { it.createdAt }

    suspend fun createLocal(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val name = "lessaddiction-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json"
            File(dir, name).writeText(BackupCodec.encode(snapshot()))
            localBackups().drop(KEEP).forEach { it.file.delete() }
        }.isSuccess
    }

    suspend fun readLocal(b: LocalBackup): BackupData? = withContext(Dispatchers.IO) {
        runCatching { BackupCodec.decode(b.file.readText()) }.getOrNull()
    }

    // ---------- File (Storage Access Framework) ----------

    suspend fun exportTo(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val text = BackupCodec.encode(snapshot())
            ctx.contentResolver.openOutputStream(uri, "w")!!.use { it.write(text.toByteArray()) }
        }.isSuccess
    }

    suspend fun readFrom(uri: Uri): BackupData? = withContext(Dispatchers.IO) {
        runCatching {
            ctx.contentResolver.openInputStream(uri)!!.use { input ->
                val bytes = input.readNBytesCompat(BackupCodec.MAX_BYTES + 1)
                if (bytes.size > BackupCodec.MAX_BYTES) null else BackupCodec.decode(String(bytes))
            }
        }.getOrNull()
    }

    companion object {
        const val KEEP = 5

        fun suggestedFileName(): String =
            "lessaddiction-backup-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) + ".json"
    }
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8_192)
    while (out.size() < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
