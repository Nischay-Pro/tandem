package app.tandemforactual.android

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TrustedCertificates
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.ui.core.session.AutomaticBackupPlatform
import app.tandemforactual.ui.core.session.AutomaticBackupResult
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.AutomaticBackups
import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.core.session.BackupDestination
import app.tandemforactual.ui.core.session.BackupFolderAccess
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.QueuedWebDavBackup
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.session.readUnlessLost
import app.tandemforactual.ui.core.session.runAutomaticBackup
import java.io.InputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

internal const val BACKUP_PASSPHRASE_STORE = "automatic_backup_passphrase"
internal const val BACKUP_WEBDAV_STORE = "automatic_backup_webdav"

/**
 * While automatic backups are on, checks a few times per backup interval whether one is due. Backups are made from the
 * device's copy and saved to the folder without a network; a WebDAV copy is queued for [AutomaticBackupUploadWorker],
 * which waits for the network "Back up using" allows.
 */
internal object AutomaticBackupScheduler {
    internal const val UNIQUE_WORK_NAME = "tandem-automatic-backup"
    internal const val UPLOAD_WORK_NAME = "tandem-automatic-backup-upload"
    internal const val FIRST_WORK_NAME = "tandem-automatic-backup-first"
    internal const val SETTINGS_SAVED_SECONDS = 5L
    internal const val FIRST_CHECK = "first-check"
    private const val CHECKS_PER_INTERVAL = 4

    fun schedule(
        context: Context,
        settings: AutomaticBackupSettings,
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (settings.enabled) {
            workManager.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                periodicRequest(settings.intervalHours),
            )
            if (settings.destination != null) {
                workManager.enqueueUniqueWork(FIRST_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, firstBackupRequest())
            }
        } else {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            workManager.cancelUniqueWork(FIRST_WORK_NAME)
        }
    }

    /** Moves a queued WebDAV upload onto the newly chosen network. */
    fun update(
        context: Context,
        network: SyncNetwork,
    ) {
        if (PendingWebDavUpload(context).read() != null) queueUpload(context, network)
    }

    fun queueUpload(
        context: Context,
        network: SyncNetwork,
    ) {
        WorkManager
            .getInstance(context.applicationContext)
            .enqueueUniqueWork(UPLOAD_WORK_NAME, ExistingWorkPolicy.REPLACE, uploadRequest(network))
    }

    internal fun periodicRequest(intervalHours: Int): PeriodicWorkRequest =
        PeriodicWorkRequestBuilder<AutomaticBackupWorker>(checkHours(intervalHours), TimeUnit.HOURS).build()

    /**
     * One check soon after a change, once the choices are saved, so a new folder gets its backup without a wait. It is
     * appended to a check that is already running, never replacing it, so a backup being written is not cut off and the
     * last choice still gets its own check, which reads the settings when it starts.
     */
    internal fun firstBackupRequest(): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<AutomaticBackupWorker>()
            .setInitialDelay(SETTINGS_SAVED_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(FIRST_CHECK to true))
            .build()

    internal fun checkHours(intervalHours: Int): Long = (intervalHours / CHECKS_PER_INTERVAL).coerceAtLeast(1).toLong()

    internal fun uploadRequest(network: SyncNetwork): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<AutomaticBackupUploadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(networkType(network)).build())
            .build()

    internal fun networkType(network: SyncNetwork): NetworkType =
        if (network == SyncNetwork.WIFI) NetworkType.UNMETERED else NetworkType.CONNECTED
}

class AutomaticBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val database = runCatching { TandemProcess.database(applicationContext) }.getOrNull() ?: return Result.retry()
        val progress = BackupProgress(BackgroundWorkProgress(applicationContext, BackgroundWork.BACKUP))
        return try {
            backUp(database, progress)
        } finally {
            progress.clear()
        }
    }

    private suspend fun backUp(
        database: TandemDatabase,
        progress: BackupProgress,
    ): Result {
        val settings = AutomaticBackupSettings.from(AppPreferencesStore(database).read().also(TrustedCertificates::restoreFrom))
        val result = runAutomaticBackup(database, AndroidAutomaticBackupPlatform(applicationContext, progress), System.currentTimeMillis())
        if (result != null && BackupDestination.WEBDAV in result.waiting) {
            AutomaticBackupScheduler.queueUpload(applicationContext, settings.network)
        }
        val retry = result?.retryLater == true && !inputData.getBoolean(AutomaticBackupScheduler.FIRST_CHECK, false)
        return if (retry) Result.retry() else Result.success()
    }
}

private class AndroidAutomaticBackupPlatform(
    private val context: Context,
    private val notification: BackupProgress,
) : AutomaticBackupPlatform {
    private val pending = PendingWebDavUpload(context)

    override fun storedSession(): String? = AndroidDeviceCredentialStore(context).readUnlessLost()

    override fun backgroundPassword(budgetId: String): String? =
        BackgroundBudgetKey
            .decode(runCatching { AndroidDeviceCredentialStore(context, BACKGROUND_KEY_STORE).read() }.getOrNull())
            ?.takeIf { it.first == budgetId }
            ?.second

    override fun passphrase(): String? = AndroidDeviceCredentialStore(context, BACKUP_PASSPHRASE_STORE).read()

    override fun planningKeys(): DeviceCredentialStore = AndroidDeviceCredentialStore(context, PLANNING_KEY_STORE)

    override fun apiClient(): TandemApiClient =
        TandemApiClient(
            allowInsecurePrivateNetwork = true,
            budgetFiles = sealedBudgetFiles(context),
            writeLock = PreferenceWriteLock(TandemProcess.database(context)),
        )

    override suspend fun openVault(
        budgetId: String,
        password: String,
    ): TandemDatabase? = AndroidEncryptedBudgetVault(context).open(budgetId, password)

    override fun hasVault(budgetId: String): Boolean = AndroidEncryptedBudgetVault(context).hasStore(budgetId)

    override fun folder(location: String): BackupFolderAccess = BackupFolder(context, location.toUri())

    override val queueWebDav: suspend (String, String, String, ByteArray) -> Unit = { name, budgetId, budgetName, bytes ->
        pending.write(QueuedWebDavBackup(name, budgetId, budgetName), bytes)
    }

    override fun clearWebDav() = pending.clear()

    override fun stamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm"))

    override fun progress(percent: Int) = notification.show(percent)
}

/** The folder the person picked, written through the storage framework so backups show up in their Files app. */
private class BackupFolder(
    private val context: Context,
    tree: Uri,
) : BackupFolderAccess {
    private val resolver = context.contentResolver
    private val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    private val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    override suspend fun save(
        name: String,
        bytes: ByteArray,
    ) {
        var partial: Uri? = null
        AutomaticBackups.saveCompletely(
            name,
            write = { partial = create(it, bytes) },
            rename = { _, to ->
                val document = checkNotNull(partial)
                val renamed = runCatching { DocumentsContract.renameDocument(resolver, document, to) }.getOrNull()
                if (renamed == null) {
                    create(to, bytes)
                    DocumentsContract.deleteDocument(resolver, document)
                }
            },
            delete = { partial?.let { DocumentsContract.deleteDocument(resolver, it) } },
        )
    }

    private fun create(
        name: String,
        bytes: ByteArray,
    ): Uri {
        val document = checkNotNull(DocumentsContract.createDocument(resolver, parent, BINARY_MIME_TYPE, name))
        var written = false
        try {
            checkNotNull(resolver.openOutputStream(document)).use { it.write(bytes) }
            written = true
        } finally {
            if (!written) runCatching { DocumentsContract.deleteDocument(resolver, document) }
        }
        return document
    }

    private fun entries(): Map<String, Uri> =
        resolver
            .query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null,
            )?.use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) {
                        put(cursor.getString(0), DocumentsContract.buildDocumentUriUsingTree(parent, cursor.getString(1)))
                    }
                }
            }.orEmpty()

    override fun names(): List<String> = entries().keys.toList()

    override fun holds(
        name: String,
        bytes: ByteArray,
    ): Boolean = entries()[name]?.let { resolver.openInputStream(it) }?.use { it.holds(bytes) } == true

    override fun delete(name: String) {
        entries()[name]?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
    }
}

private class BackupProgress(
    private val notification: BackgroundWorkProgress,
) {
    fun show(percent: Int) = notification.show(R.string.progress_backing_up, percent)

    fun clear() = notification.clear()
}

/** Whether the stream gives exactly [bytes], read a piece at a time. */
private fun InputStream.holds(bytes: ByteArray): Boolean {
    val piece = ByteArray(DEFAULT_BUFFER_SIZE)
    var at = 0
    while (true) {
        val read = read(piece)
        if (read < 0) return at == bytes.size
        if (at + read > bytes.size || !piece.sameAs(read, bytes, at)) return false
        at += read
    }
}

private fun ByteArray.sameAs(
    length: Int,
    other: ByteArray,
    from: Int,
): Boolean = (0 until length).all { this[it] == other[from + it] }
