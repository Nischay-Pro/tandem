@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.BACKUP_WEBDAV_KEYCHAIN
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.session.NetworkKind
import app.tandemforactual.ui.core.session.PendingWebDavBackup
import app.tandemforactual.ui.core.session.QueuedWebDavBackup
import app.tandemforactual.ui.core.session.allowsUpload
import app.tandemforactual.ui.core.session.uploadQueuedWebDavBackup
import kotlin.coroutines.resume
import kotlin.time.Clock
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSRecursiveLock
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.Network.nw_path_get_status
import platform.Network.nw_path_is_constrained
import platform.Network.nw_path_is_expensive
import platform.Network.nw_path_monitor_cancel
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.darwin.dispatch_queue_create
import platform.posix.memcpy

/**
 * The newest automatic backup waiting to go to WebDAV, in Application Support, which iOS leaves out of device
 * backups. The details are written last, so a half-written upload is never read.
 */
internal class IosPendingWebDavBackup : PendingWebDavBackup {
    private val files get() = NSFileManager.defaultManager

    private val directory: String by lazy {
        val support =
            checkNotNull(
                files
                    .URLForDirectory(
                        directory = NSApplicationSupportDirectory,
                        inDomain = NSUserDomainMask,
                        appropriateForURL = null,
                        create = true,
                        error = null,
                    )?.path,
            )
        "$support/automatic-backup-upload"
    }
    private val bytes get() = "$directory/backup"
    private val about get() = "$directory/about"

    override fun write(
        upload: QueuedWebDavBackup,
        content: ByteArray,
    ) {
        locked {
            clear()
            files.createDirectoryAtPath(directory, withIntermediateDirectories = true, attributes = null, error = null)
            check(content.toNSData().writeToFile(bytes, atomically = true)) { "The backup couldn’t be queued" }
            val details = listOf(upload.name, upload.budgetId, upload.budgetName).joinToString("\n").encodeToByteArray()
            check(details.toNSData().writeToFile(about, atomically = true)) { "The backup couldn’t be queued" }
        }
    }

    override fun read(): QueuedWebDavBackup? =
        locked {
            val lines =
                NSData
                    .dataWithContentsOfFile(about)
                    ?.toByteArray()
                    ?.decodeToString()
                    ?.split("\n", limit = QUEUED_BACKUP_LINES)
            if (lines == null || lines.size != QUEUED_BACKUP_LINES || !files.fileExistsAtPath(bytes)) return@locked null
            QueuedWebDavBackup(lines[0], lines[1], lines[2])
        }

    override fun readWithContent(): Pair<QueuedWebDavBackup, ByteArray>? =
        locked {
            val upload = read() ?: return@locked null
            NSData.dataWithContentsOfFile(bytes)?.let { upload to it.toByteArray() }
        }

    override fun clear() {
        locked {
            files.removeItemAtPath(about, error = null)
            files.removeItemAtPath(bytes, error = null)
        }
    }

    override fun clearIfStill(upload: QueuedWebDavBackup) {
        locked {
            if (read() == upload) clear()
        }
    }

    private fun <T> locked(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }

    private companion object {
        val lock = NSRecursiveLock()
    }
}

/**
 * Uploads a queued automatic backup to WebDAV when the current network suits "Back up using"; otherwise it stays
 * queued for the next open or background refresh.
 */
internal suspend fun uploadQueuedIosWebDavBackup() {
    withContext(Dispatchers.IO) {
        val pending = IosPendingWebDavBackup()
        if (pending.read() != null) {
            uploadQueuedWebDavBackup(
                AppPreferencesStore(iosTandemDatabase),
                pending,
                password = { IosDeviceCredentialStore(SecurityIosKeychainClient(BACKUP_WEBDAV_KEYCHAIN)).read() },
                now = { Clock.System.now().toEpochMilliseconds() },
                networkAllows = { it.allowsUpload(currentNetwork()) },
            )
        }
    }
}

/** The network iOS would use now; expensive or constrained paths, such as mobile data or a hotspot, count as metered. */
private suspend fun currentNetwork(): NetworkKind? =
    withTimeoutOrNull(NETWORK_CHECK_MILLIS) {
        suspendCancellableCoroutine { continuation ->
            val monitor = nw_path_monitor_create()
            nw_path_monitor_set_queue(monitor, dispatch_queue_create("app.tandemforactual.backup-network", null))
            nw_path_monitor_set_update_handler(monitor) { path ->
                nw_path_monitor_cancel(monitor)
                val kind =
                    when {
                        nw_path_get_status(path) != nw_path_status_satisfied -> null
                        nw_path_is_expensive(path) || nw_path_is_constrained(path) -> NetworkKind.METERED
                        else -> NetworkKind.UNMETERED
                    }
                if (continuation.isActive) continuation.resume(kind)
            }
            continuation.invokeOnCancellation { nw_path_monitor_cancel(monitor) }
            nw_path_monitor_start(monitor)
        }
    }

private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

private fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private const val NETWORK_CHECK_MILLIS = 5 * MILLIS_PER_SECOND
private const val QUEUED_BACKUP_LINES = 3
