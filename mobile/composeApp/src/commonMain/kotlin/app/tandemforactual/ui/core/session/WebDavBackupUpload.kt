package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TrustedCertificates
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.data.store.AppPreferencesStore
import kotlinx.coroutines.CancellationException

/** An automatic backup waiting to go to WebDAV. */
data class QueuedWebDavBackup(
    val name: String,
    val budgetId: String,
    val budgetName: String,
)

/**
 * Where the platform keeps the newest automatic backup waiting for WebDAV, in the app's own storage. It holds the same
 * bytes as the folder copy, so an encrypted budget's backup is already sealed here.
 */
interface PendingWebDavBackup {
    /** Replaces any earlier upload. */
    fun write(
        upload: QueuedWebDavBackup,
        content: ByteArray,
    )

    fun read(): QueuedWebDavBackup?

    /** The queued upload with its bytes, read together so a backup written meanwhile cannot mix the two. */
    fun readWithContent(): Pair<QueuedWebDavBackup, ByteArray>?

    fun clear()

    /** Clears only [upload], so a backup queued while it was uploading still goes up. */
    fun clearIfStill(upload: QueuedWebDavBackup)
}

/** Whether a WebDAV upload may use [current]; with no network known it waits. */
fun SyncNetwork.allowsUpload(current: NetworkKind?): Boolean =
    current != null && (this != SyncNetwork.WIFI || current == NetworkKind.UNMETERED)

/**
 * Uploads the queued backup to WebDAV once [networkAllows] the network "Back up using" names, trims this budget's old
 * copies there, and records how it went. Returns false when it should be tried again later.
 */
suspend fun uploadQueuedWebDavBackup(
    store: AppPreferencesStore,
    pending: PendingWebDavBackup,
    password: () -> String?,
    now: () -> Long,
    networkAllows: suspend (SyncNetwork) -> Boolean = { true },
    connect: (url: String, user: String, password: String) -> WebDavClient =
        { url, user, secret -> WebDavClient.connect(url, user, secret) },
): Boolean =
    try {
        val (upload, content) = pending.readWithContent() ?: return true
        val preferences = store.read().also(TrustedCertificates::restoreFrom)
        val settings = AutomaticBackupSettings.from(preferences)
        val url = settings.webDavUrl?.takeIf { settings.enabled }
        if (url == null) {
            pending.clear()
            return true
        }
        if (!networkAllows(settings.network)) return false
        val last =
            AutomaticBackupResult.decode(preferences[AutomaticBackupResult.KEY])
                ?: AutomaticBackupResult(AutomaticBackupResult.Outcome.SAVED)
        val secret = runCatching(password).getOrNull()
        val problem =
            if (secret == null) {
                BackupProblem.WEBDAV_PASSWORD
            } else {
                uploadTo({ connect(url, settings.webDavUser.orEmpty(), secret) }, settings.keep, upload, content)
            }
        if (problem == null) {
            pending.clearIfStill(upload)
            last.uploaded().preferences(now()).forEach { (name, value) -> store.putValue(name, value) }
            true
        } else {
            store.putValue(AutomaticBackupResult.KEY, last.uploadFailed(problem).encode())
            false
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        false
    }

private suspend fun uploadTo(
    client: () -> WebDavClient,
    keep: Int,
    upload: QueuedWebDavBackup,
    bytes: ByteArray,
): BackupProblem? =
    try {
        client().use { dav ->
            dav.check()
            AutomaticBackups.saveCompletely(upload.name, { dav.upload(it, bytes) }, dav::move, dav::delete)
            AutomaticBackups.toDelete(dav.list(), upload.budgetId, keep).forEach { dav.delete(it) }
        }
        null
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        (error as? BackupProblemException)?.problem ?: BackupProblem.WEBDAV
    }
