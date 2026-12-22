package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.database.encryptedTandemDatabasePath
import app.tandemforactual.ui.core.BACKUP_PASSPHRASE_KEYCHAIN
import app.tandemforactual.ui.core.BACKUP_WEBDAV_KEYCHAIN
import app.tandemforactual.ui.core.PLANNING_KEYS_KEYCHAIN
import app.tandemforactual.ui.core.SAVED_SERVERS_KEYCHAIN
import app.tandemforactual.ui.core.session.DeviceErasure
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory

/** Deletes every file and saved secret that holds something of a budget, wherever iOS keeps it. */
@OptIn(ExperimentalForeignApi::class)
internal class IosDeviceErasure(
    private val support: String = encryptedTandemDatabasePath("").trimEnd('/'),
    private val shared: () -> List<String> = ::sharedFiles,
    private val forgetSecrets: () -> Unit = ::forgetIosSecrets,
) : DeviceErasure {
    private val files = NSFileManager.defaultManager
    private val mark = "$support/erase-pending"

    override val pending: Boolean get() = files.fileExistsAtPath(mark)

    override fun begin() {
        check(files.createFileAtPath(mark, contents = null, attributes = null)) { "Couldn’t start erasing" }
    }

    override fun cancel() {
        delete(mark)
    }

    override fun finish(): Boolean {
        val forgotten = runCatching(forgetSecrets).isSuccess
        val vaults = named { it.startsWith(VAULT_PREFIX) }
        val kept = FOLDERS.flatMap { folder -> namesIn("$support/$folder").map { "$support/$folder/$it" } }
        val deleted = (kept + vaults + shared()).map(::delete)
        return forgotten && deleted.all { it } && delete(mark)
    }

    /** Finishes an erase that was cut short, before anything opens. The main database goes whole, settings included. */
    fun finishInterrupted() {
        if (!pending) return
        if (named { it.startsWith(MAIN_DATABASE) }.map(::delete).all { it }) finish()
    }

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

private fun forgetIosSecrets() {
    val stores =
        listOf(SAVED_SERVERS_KEYCHAIN, PLANNING_KEYS_KEYCHAIN, BACKUP_PASSPHRASE_KEYCHAIN, BACKUP_WEBDAV_KEYCHAIN)
            .map { IosDeviceCredentialStore(SecurityIosKeychainClient(it)) }
    (stores + IosDeviceCredentialStore() + iosBackgroundBudgetKeyStore()).forEach { it.clear() }
    IosEncryptedBudgetVault().deleteAll()
    IosDeviceAuthenticator().eraseAllSecrets()
}
