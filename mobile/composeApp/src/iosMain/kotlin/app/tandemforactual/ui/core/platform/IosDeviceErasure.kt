package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.database.ApplicationSupportUnavailableException
import app.tandemforactual.data.database.encryptedTandemDatabasePath
import app.tandemforactual.ui.core.BACKUP_PASSPHRASE_KEYCHAIN
import app.tandemforactual.ui.core.BACKUP_WEBDAV_KEYCHAIN
import app.tandemforactual.ui.core.PLANNING_KEYS_KEYCHAIN
import app.tandemforactual.ui.core.SAVED_SERVERS_KEYCHAIN
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.DeviceErasure
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURLCache

/** Deletes every file and saved secret that holds something of a budget, wherever iOS keeps it. */
@OptIn(ExperimentalForeignApi::class)
internal class IosDeviceErasure(
    private val support: String = encryptedTandemDatabasePath("").trimEnd('/'),
    private val shared: () -> List<String> = ::sharedFiles,
    private val forgetSecrets: () -> Boolean = ::forgetIosSecrets,
) : DeviceErasure {
    private val files = NSFileManager.defaultManager
    private val mark = "$support/erase-pending"
    private val databaseGone = "$support/erase-database-gone"
    private val checked = "$support/leftovers-checked"

    override val pending: Boolean get() = files.fileExistsAtPath(mark)

    override var leftoversChecked: Boolean
        get() = files.fileExistsAtPath(checked)
        set(value) {
            if (value) write(checked) else delete(checked)
        }

    override fun begin() {
        delete(databaseGone)
        write(mark)
        IosRunningSyncs.cancelAll()
    }

    override fun cancel() {
        if (!delete(mark)) delete(mark)
    }

    override val databaseEmpty: Boolean get() = files.fileExistsAtPath(databaseGone)

    override fun databaseEmptied() = write(databaseGone)

    override fun finish(): Boolean = deleteAll() && delete(mark)

    private fun deleteAll(): Boolean {
        val forgotten = forgetSecrets()
        val vaults = named { it.startsWith(VAULT_PREFIX) || it.startsWith("$MAIN_DATABASE.kept") }
        val kept = FOLDERS.flatMap { folder -> namesIn("$support/$folder").map { "$support/$folder/$it" } }
        val deleted = (kept + vaults + shared()).map(::delete)
        return forgotten && deleted.all { it }
    }

    /**
     * Finishes an erase that was cut short, before anything opens, and returns whether there was one. The main database goes
     * whole, settings included, unless it was already emptied.
     */
    fun finishInterrupted(): Boolean {
        if (!pending) return false
        val emptied = databaseEmpty || named { it.startsWith(MAIN_DATABASE) }.map(::delete).all { it }
        if (emptied && files.createFileAtPath(databaseGone, contents = null, attributes = null)) finish() else deleteAll()
        return true
    }

    private fun write(path: String) =
        check(files.createFileAtPath(path, contents = null, attributes = null)) { "Couldn’t save how far erasing got" }

    override fun copiedBudgetIds(): Set<String> =
        namesIn("$support/${FOLDERS.first()}")
            .filter { name -> COPY_SUFFIXES.any { name.endsWith(it) } }
            .mapTo(mutableSetOf()) { it.substringBefore(COPY_SUFFIXES.first()) }

    private fun named(matches: (String) -> Boolean): List<String> = namesIn(support).filter(matches).map { "$support/$it" }

    private fun delete(path: String): Boolean = !files.fileExistsAtPath(path) || files.removeItemAtPath(path, error = null)

    private companion object {
        const val MAIN_DATABASE = "tandem.db"
        const val VAULT_PREFIX = "budget-"
        val FOLDERS = listOf("actual", "inbox", "automatic-backup-upload", "bank-icons", "crash-reports")
        val COPY_SUFFIXES = listOf(".sqlite", ".sqlite.sealed")
    }
}

private const val APP_GROUP = "group.app.tandemforactual.ios"
private const val WIDGET_SUMMARY = "widget-summary.json"

@OptIn(ExperimentalForeignApi::class)
private fun namesIn(folder: String): List<String> =
    NSFileManager.defaultManager
        .contentsOfDirectoryAtPath(folder, null)
        .orEmpty()
        .filterIsInstance<String>()

/** Exports and receipts handed to the share sheet, and the summary the widgets show. */
private fun sharedFiles(): List<String> {
    val temporary = NSTemporaryDirectory().trimEnd('/')
    val group = NSFileManager.defaultManager.containerURLForSecurityApplicationGroupIdentifier(APP_GROUP)?.path
    return namesIn(temporary).map { "$temporary/$it" } + listOfNotNull(group?.let { "$it/$WIDGET_SUMMARY" })
}

private fun forgetIosSecrets(): Boolean {
    NSURLCache.sharedURLCache.removeAllCachedResponses()
    IosEncryptedBudgetVault().deleteAll()
    IosDeviceAuthenticator().eraseAllSecrets()
    val stores =
        listOf(SAVED_SERVERS_KEYCHAIN, PLANNING_KEYS_KEYCHAIN, BACKUP_PASSPHRASE_KEYCHAIN, BACKUP_WEBDAV_KEYCHAIN)
            .map { IosDeviceCredentialStore(SecurityIosKeychainClient(it)) } + IosDeviceCredentialStore() + iosBackgroundBudgetKeyStore()
    return stores.map(::forget).all { it }
}

private fun forget(store: DeviceCredentialStore): Boolean =
    try {
        store.clear()
        true
    } catch (_: IllegalStateException) {
        false
    }

/**
 * Finishes an erase that was cut short as the app starts, before the database opens, and returns whether there was one, so
 * Swift clears what still shows. Without Application Support there is nothing to finish.
 */
fun finishInterruptedIosErase(): Boolean =
    try {
        IosDeviceErasure().finishInterrupted()
    } catch (_: ApplicationSupportUnavailableException) {
        false
    }
