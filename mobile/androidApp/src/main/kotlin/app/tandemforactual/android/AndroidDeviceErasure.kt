package app.tandemforactual.android

import android.annotation.SuppressLint
import android.content.Context
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.DeviceErasure
import java.io.File
import java.io.FileOutputStream

/** Deletes every file and saved secret that holds something of a budget, wherever Android keeps it. */
internal class AndroidDeviceErasure(
    context: Context,
    private val stores: List<DeviceCredentialStore> = credentialStores(context),
) : DeviceErasure {
    private val appContext = context.applicationContext
    private val mark = File(appContext.noBackupFilesDir, "erase-pending")
    private val copies = File(appContext.noBackupFilesDir, "actual")

    override val pending: Boolean get() = mark.exists()

    override fun begin() {
        FileOutputStream(mark).use {
            it.write(1)
            it.fd.sync()
        }
    }

    override fun cancel() {
        mark.delete()
    }

    override fun finish(): Boolean {
        val forgotten = stores.map { store -> runCatching { store.clear() }.isSuccess }
        AndroidEncryptedBudgetVault(appContext).deleteAll()
        val emptied = listOf(SECRETS_FILE, WidgetSettings.FILE).map(::emptyPreferences)
        val files = folders().flatMap { it.listFiles().orEmpty().toList() } + databases { it.startsWith(VAULT_PREFIX) }
        val deleted = files.map { it.deleteRecursively() }
        return (forgotten + emptied + deleted).all { it } && (!mark.exists() || mark.delete())
    }

    /** Finishes an erase that was cut short, before anything opens. The main database goes whole, settings included. */
    fun finishInterrupted() {
        if (!pending) return
        databases { it.startsWith(MAIN_DATABASE) }.forEach { it.delete() }
        if (databases { it.startsWith(MAIN_DATABASE) }.isEmpty()) finish()
    }

    override fun copiedBudgetIds(): Set<String> =
        copies
            .list()
            .orEmpty()
            .filter { name -> COPY_SUFFIXES.any { name.endsWith(it) } }
            .mapTo(mutableSetOf()) { it.substringBefore(COPY_SUFFIXES.first()) }

    private fun folders() =
        listOf("actual", "inbox", "automatic-backup-upload").map { File(appContext.noBackupFilesDir, it) } +
            listOf("bank-icons", "crash-reports").map { File(appContext.filesDir, it) } +
            listOf("exports", "receipts").map { File(appContext.cacheDir, it) }

    private fun databases(named: (String) -> Boolean): List<File> =
        appContext
            .getDatabasePath(MAIN_DATABASE)
            .parentFile
            ?.listFiles { file -> named(file.name) }
            .orEmpty()
            .toList()

    @SuppressLint("UseKtx")
    private fun emptyPreferences(name: String): Boolean =
        appContext
            .getSharedPreferences(name, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

    private companion object {
        const val MAIN_DATABASE = "tandem.db"
        const val VAULT_PREFIX = "budget-"
        val COPY_SUFFIXES = listOf(".sqlite", ".sqlite.sealed")

        fun credentialStores(context: Context): List<DeviceCredentialStore> =
            listOf(AndroidDeviceCredentialStore(context)) +
                listOf(SAVED_SERVERS_STORE, PLANNING_KEY_STORE, BACKGROUND_KEY_STORE, BACKUP_PASSPHRASE_STORE, BACKUP_WEBDAV_STORE)
                    .map { AndroidDeviceCredentialStore(context, it) }
    }
}
