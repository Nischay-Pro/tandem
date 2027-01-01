package app.tandemforactual.android

import android.annotation.SuppressLint
import android.content.Context
import androidx.work.Operation
import androidx.work.WorkManager
import app.tandemforactual.android.tasker.AutomationCalls
import app.tandemforactual.android.tasker.TaskerKey
import app.tandemforactual.android.watch.WATCH_LINK_STORE
import app.tandemforactual.android.watch.unlinkWatches
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.DeviceErasure
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.runBlocking

/** Deletes every file and saved secret that holds something of a budget, wherever Android keeps it. */
internal class AndroidDeviceErasure(
    context: Context,
    private val stores: List<DeviceCredentialStore> = credentialStores(context),
    private val stopWork: (Context) -> Unit = ::stopBudgetWork,
    private val unlink: (Context) -> Boolean = ::unlinkOrForgetWatches,
) : DeviceErasure {
    private val appContext = context.applicationContext
    private val mark = File(appContext.noBackupFilesDir, "erase-pending")
    private val databaseGone = File(appContext.noBackupFilesDir, "erase-database-gone")
    private val checked = File(appContext.noBackupFilesDir, "leftovers-checked")
    private val copies = File(appContext.noBackupFilesDir, "actual")

    override val pending: Boolean get() = mark.exists()

    override var leftoversChecked: Boolean
        get() = checked.exists()
        set(value) {
            if (value) write(checked) else checked.delete()
        }

    override fun begin() {
        databaseGone.delete()
        write(mark)
        stopWork(appContext)
    }

    override fun cancel() {
        if (!mark.delete()) mark.delete()
    }

    override val databaseEmpty: Boolean get() = databaseGone.exists()

    override fun databaseEmptied() = write(databaseGone)

    override fun finish(): Boolean = deleteAll() && (!mark.exists() || mark.delete())

    /**
     * Finishes an erase that was cut short, before anything opens, and returns whether there was one. The main database goes
     * whole, settings included, unless it was already emptied.
     */
    fun finishInterrupted(): Boolean {
        if (!pending) return false
        if (!databaseEmpty) databases { it.startsWith(MAIN_DATABASE) }.forEach { it.delete() }
        val emptied = databaseEmpty || databases { it.startsWith(MAIN_DATABASE) }.isEmpty()
        if (emptied && attempt { databaseEmptied() }) finish() else deleteAll()
        return true
    }

    private fun deleteAll(): Boolean {
        val forgotten = stores.map(::forget)
        val emptied = PREFERENCES.map(::emptyPreferences)
        val databases = databases { it.startsWith(VAULT_PREFIX) || it.startsWith("$MAIN_DATABASE.kept") }
        val files = folders().flatMap { it.listFiles().orEmpty().toList() } + databases
        val deleted = files.map { it.deleteRecursively() }
        return (forgotten + emptied + deleted + unlink(appContext)).all { it }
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
        val PREFERENCES = listOf(VAULT_FILE, SECRETS_FILE, WidgetSettings.FILE, TaskerKey.FILE)
        const val MAIN_DATABASE = "tandem.db"
        const val VAULT_PREFIX = "budget-"
        val COPY_SUFFIXES = listOf(".sqlite", ".sqlite.sealed")

        fun credentialStores(context: Context): List<DeviceCredentialStore> =
            listOf(AndroidDeviceCredentialStore(context)) +
                listOf(SAVED_SERVERS_STORE, PLANNING_KEY_STORE, BACKGROUND_KEY_STORE, BACKUP_PASSPHRASE_STORE, BACKUP_WEBDAV_STORE)
                    .map { AndroidDeviceCredentialStore(context, it) }
    }
}

private fun write(file: File) =
    FileOutputStream(file).use {
        it.write(1)
        it.fd.sync()
    }

/** A secret is gone once its sealed value is, even when Android can't delete the key that opened it. */
private fun forget(store: DeviceCredentialStore): Boolean = attempt { store.clear() } || attempt { check(store.read() == null) }

/** Whether [work] ended well; the Keystore and storage fail with these. */
private inline fun attempt(work: () -> Unit): Boolean =
    try {
        work()
        true
    } catch (_: GeneralSecurityException) {
        false
    } catch (_: ProviderException) {
        false
    } catch (_: IOException) {
        false
    } catch (_: IllegalStateException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

/** Links that can't be read are forgotten instead, so their watches can't connect again either. */
private fun unlinkOrForgetWatches(context: Context): Boolean =
    runBlocking { unlinkWatches(context) } || forget(AndroidDeviceCredentialStore(context, WATCH_LINK_STORE))

/** Cancels sync, backups and uploads, and waits a moment for what's running to stop. */
private fun stopBudgetWork(context: Context) {
    val manager = WorkManager.getInstance(context)
    val names =
        listOf(
            BackgroundBudgetSyncScheduler.UNIQUE_WORK_NAME,
            AutomationCalls.SYNC_WORK,
            AutomaticBackupScheduler.UNIQUE_WORK_NAME,
            AutomaticBackupScheduler.UPLOAD_WORK_NAME,
        )
    names.map(manager::cancelUniqueWork).forEach(::awaitStop)
}

/** Work that won't stop in time can't write a budget back either, since the erase turns its writes away. */
private fun awaitStop(stopping: Operation) {
    try {
        stopping.result.get(STOP_WORK_SECONDS, TimeUnit.SECONDS)
    } catch (_: TimeoutException) {
        return
    } catch (_: ExecutionException) {
        return
    }
}

private const val STOP_WORK_SECONDS = 5L
