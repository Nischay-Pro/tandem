@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package app.tandemforactual.ui.core.platform

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.IosActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.ui.core.BACKUP_PASSPHRASE_KEYCHAIN
import app.tandemforactual.ui.core.PLANNING_KEYS_KEYCHAIN
import app.tandemforactual.ui.core.POSIX_LOCALE_ID
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.AutomaticBackupPlatform
import app.tandemforactual.ui.core.session.AutomaticBackups
import app.tandemforactual.ui.core.session.BackupFolderAccess
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.QueuedWebDavBackup
import kotlin.io.encoding.Base64
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingMappedIfSafe
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcmp
import platform.posix.memcpy

/**
 * What an automatic backup needs on iOS: the keychain, the device's copy, a bookmarked folder in Files and the queue for
 * WebDAV.
 */
internal class IosAutomaticBackupPlatform : AutomaticBackupPlatform {
    override fun storedSession(): String? = IosDeviceCredentialStore().read()

    override fun backgroundPassword(budgetId: String): String? = iosReadablePassword(budgetId)

    override fun passphrase(): String? = IosDeviceCredentialStore(SecurityIosKeychainClient(BACKUP_PASSPHRASE_KEYCHAIN)).read()

    override fun planningKeys(): DeviceCredentialStore = IosDeviceCredentialStore(SecurityIosKeychainClient(PLANNING_KEYS_KEYCHAIN))

    override fun apiClient(): TandemApiClient =
        TandemApiClient(
            allowInsecurePrivateNetwork = true,
            budgetFiles = IosActualBudgetFiles(),
            today = ::platformTodayIsoDate,
            writeLock = PreferenceWriteLock(iosTandemDatabase),
        )

    override suspend fun openVault(
        budgetId: String,
        password: String,
    ): TandemDatabase? = IosEncryptedBudgetVault().open(budgetId, password)

    override fun hasVault(budgetId: String): Boolean = IosEncryptedBudgetVault().hasStore(budgetId)

    override fun folder(location: String): BackupFolderAccess = IosBackupFolder(location)

    private val pending = IosPendingWebDavBackup()

    override val queueWebDav: suspend (String, String, String, ByteArray) -> Unit = { name, budgetId, budgetName, bytes ->
        pending.write(QueuedWebDavBackup(name, budgetId, budgetName), bytes)
    }

    override fun clearWebDav() = pending.clear()

    override fun stamp(): String =
        NSDateFormatter()
            .apply {
                locale = NSLocale(localeIdentifier = POSIX_LOCALE_ID)
                dateFormat = "yyyy-MM-dd-HHmm"
            }.stringFromDate(NSDate())
}

/**
 * A folder the person picked in Files, reached through a security-scoped bookmark so backups land there, iCloud Drive
 * included, long after the picker closed.
 */
internal class IosBackupFolder(
    location: String,
) : BackupFolderAccess {
    private val url: NSURL = checkNotNull(resolve(location)) { "The backup folder can no longer be opened" }

    override suspend fun save(
        name: String,
        bytes: ByteArray,
    ) = inFolder {
        AutomaticBackups.saveCompletely(
            name,
            write = { partial ->
                val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
                check(data.writeToFile(checkNotNull(child(partial).path), atomically = true)) { "The backup couldn’t be written" }
            },
            rename = { from, to ->
                check(NSFileManager.defaultManager.moveItemAtURL(child(from), toURL = child(to), error = null)) {
                    "The backup couldn’t be finished"
                }
            },
            delete = { partial -> NSFileManager.defaultManager.removeItemAtURL(child(partial), error = null) },
        )
    }

    override fun names(): List<String> =
        inFolderNow {
            val path = url.path ?: return@inFolderNow emptyList()
            NSFileManager.defaultManager
                .contentsOfDirectoryAtPath(path, error = null)
                .orEmpty()
                .filterIsInstance<String>()
        }

    override fun holds(
        name: String,
        bytes: ByteArray,
    ): Boolean =
        inFolderNow {
            // Mapped, so the file is compared without being read into memory.
            val data =
                child(name).path?.let { NSData.dataWithContentsOfFile(it, options = NSDataReadingMappedIfSafe, error = null) }
                    ?: return@inFolderNow false
            data.length == bytes.size.toULong() &&
                (bytes.isEmpty() || bytes.usePinned { memcmp(data.bytes, it.addressOf(0), bytes.size.toULong()) == 0 })
        }

    override fun delete(name: String) {
        inFolderNow { NSFileManager.defaultManager.removeItemAtURL(child(name), error = null) }
    }

    private fun child(name: String): NSURL = checkNotNull(url.URLByAppendingPathComponent(name))

    private suspend fun <T> inFolder(block: suspend () -> T): T {
        val accessing = url.startAccessingSecurityScopedResource()
        try {
            return block()
        } finally {
            if (accessing) url.stopAccessingSecurityScopedResource()
        }
    }

    private fun <T> inFolderNow(block: () -> T): T {
        val accessing = url.startAccessingSecurityScopedResource()
        try {
            return block()
        } finally {
            if (accessing) url.stopAccessingSecurityScopedResource()
        }
    }

    companion object {
        private const val PREFIX = "ios-bookmark:"

        /** The folder a stored location points to, or null when its bookmark no longer resolves. */
        fun resolve(location: String): NSURL? =
            location
                .removePrefix(PREFIX)
                .takeIf { location.startsWith(PREFIX) }
                ?.let { runCatching { Base64.decode(it) }.getOrNull() }
                ?.let { bytes -> bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) } }
                ?.let {
                    NSURL.URLByResolvingBookmarkData(
                        it,
                        options = 0u,
                        relativeToURL = null,
                        bookmarkDataIsStale = null,
                        error = null,
                    )
                }

        /** The location to store for a folder the picker returned, or null when iOS won't bookmark it. */
        fun locationFor(folder: NSURL): String? {
            val accessing = folder.startAccessingSecurityScopedResource()
            try {
                val bookmark = folder.bookmarkDataWithOptions(0u, includingResourceValuesForKeys = null, relativeToURL = null, error = null)
                return bookmark?.let { PREFIX + Base64.encode(it.copyBytes()) }
            } finally {
                if (accessing) folder.stopAccessingSecurityScopedResource()
            }
        }
    }
}

private fun NSData.copyBytes(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
