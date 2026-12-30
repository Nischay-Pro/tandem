package app.tandemforactual.android

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.session.PendingWebDavBackup
import app.tandemforactual.ui.core.session.QueuedWebDavBackup
import app.tandemforactual.ui.core.session.readUnlessLost
import app.tandemforactual.ui.core.session.uploadQueuedWebDavBackup
import java.io.File

/** The newest automatic backup waiting to go to WebDAV, kept in the app's storage that isn't backed up. */
internal class PendingWebDavUpload(
    private val directory: File,
) : PendingWebDavBackup {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "automatic-backup-upload"))

    private val bytes get() = File(directory, "backup")
    private val about get() = File(directory, "about")

    /** [about] is written last, so a half-written upload is never read. */
    override fun write(
        upload: QueuedWebDavBackup,
        content: ByteArray,
    ) {
        synchronized(lock) {
            clear()
            directory.mkdirs()
            bytes.writeBytes(content)
            about.writeText(listOf(upload.name, upload.budgetId, upload.budgetName).joinToString("\n"))
        }
    }

    override fun read(): QueuedWebDavBackup? =
        synchronized(lock) {
            val lines = runCatching { about.readText() }.getOrNull()?.split("\n", limit = QUEUED_FIELDS) ?: return null
            if (lines.size != QUEUED_FIELDS || !bytes.isFile) return null
            QueuedWebDavBackup(lines[0], lines[1], lines[2])
        }

    override fun readWithContent(): Pair<QueuedWebDavBackup, ByteArray>? =
        synchronized(lock) {
            read()?.let { it to bytes.readBytes() }
        }

    override fun clear() {
        synchronized(lock) {
            about.delete()
            bytes.delete()
        }
    }

    override fun clearIfStill(upload: QueuedWebDavBackup) {
        synchronized(lock) {
            if (read() == upload) clear()
        }
    }

    private companion object {
        val lock = Any()
    }
}

/** Uploads the queued backup to WebDAV once the network "Back up using" allows is there, then trims old copies. */
class AutomaticBackupUploadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val pending = PendingWebDavUpload(applicationContext)
        val queued = runCatching { pending.read() }
        return when {
            queued.isFailure -> Result.retry()
            queued.getOrNull() == null -> Result.success()
            else -> upload(pending)
        }
    }

    private suspend fun upload(pending: PendingWebDavUpload): Result {
        val database = runCatching { TandemProcess.database(applicationContext) }.getOrNull() ?: return Result.retry()
        val finished =
            uploadQueuedWebDavBackup(
                AppPreferencesStore(database),
                pending,
                password = { AndroidDeviceCredentialStore(applicationContext, BACKUP_WEBDAV_STORE).readUnlessLost() },
                now = System::currentTimeMillis,
            )
        return if (finished) Result.success() else Result.retry()
    }
}

private const val QUEUED_FIELDS = 3
