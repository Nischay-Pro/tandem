package app.tandemforactual.android

import android.content.Context
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.android.tasker.TaskerKey
import app.tandemforactual.data.database.AndroidActualBudgetFiles
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.QueuedWebDavBackup
import java.io.File
import java.security.KeyStoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val TASKER = "net.dinglisch.android.taskerm"

@RunWith(RobolectricTestRunner::class)
class AndroidDeviceErasureTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val copies = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
    private val secrets = Secrets()
    private var stopped = 0
    private var unlinked = 0
    private var unlinks = true
    private val erasure = erasure()

    private fun erasure() =
        AndroidDeviceErasure(
            context,
            listOf(secrets),
            stopWork = { stopped += 1 },
            unlink = {
                unlinked += 1
                unlinks
            },
        )

    private class Secrets : DeviceCredentialStore {
        var saved: String? = "budget"
        var fails = false
        var keyStays = false

        override fun read(): String? = saved

        override fun write(value: String) {
            saved = value
        }

        override fun clear() {
            check(!fails) { "Keystore busy" }
            saved = null
            if (keyStays) throw KeyStoreException("The key can't be deleted")
        }
    }

    private fun write(
        folder: File,
        name: String,
    ) = File(folder, name).apply {
        parentFile?.mkdirs()
        writeText("budget-1")
    }

    /** Everything Tandem keeps for a budget, made the way the app makes it where that needs no key. */
    private fun fillDevice(): List<File> {
        copies.install("budget-1", ByteArray(0)).close()
        copies.retire("budget-1", "reset-1")
        val live = copies.install("budget-1", ByteArray(0))
        live.execute("CREATE TABLE t (v TEXT)")
        live.close()
        PendingWebDavUpload(context).write(QueuedWebDavBackup("backup", "budget-1", "Home"), byteArrayOf(1))
        val databases = context.getDatabasePath("tandem.db").parentFile!!
        val noBackup = context.noBackupFilesDir
        return listOf(
            File(noBackup, "actual/budget-1.sqlite"),
            File(noBackup, "actual/backups/budget-1-reset-1.sqlite"),
            File(noBackup, "automatic-backup-upload/backup"),
            write(File(noBackup, "actual"), "budget-1.sqlite-wal"),
            write(File(noBackup, "actual"), "budget-2.sqlite.sealed"),
            write(File(noBackup, "actual"), "budget-2.sqlite.key"),
            write(File(noBackup, "actual/scratch/run-1"), "backup-picked-1"),
            write(File(noBackup, "actual/scratch/run-1"), "backup-unsealed-1"),
            write(File(noBackup, "actual/scratch/run-1"), "backup-database-1"),
            write(File(noBackup, "inbox"), "budget-2.inbox"),
            write(databases, "budget-0a1b.db"),
            write(databases, "budget-0a1b.db-wal"),
            write(databases, "tandem.db.kept-1"),
            write(context.filesDir.resolve("bank-icons"), "bank.example.png"),
            write(context.filesDir.resolve("crash-reports"), "crash-1.txt"),
            write(context.cacheDir.resolve("exports"), "Home.csv"),
            write(context.cacheDir.resolve("receipts"), "receipt.jpg"),
        ).onEach { assertTrue(it.path, it.isFile) }
    }

    @Test
    fun finishingLeavesNoFileOfAnyBudget() {
        val files = fillDevice()
        WidgetSettings.setAccount(context, widgetId = 7, accountId = "account-1", accountName = "Everyday")
        assertEquals(setOf("budget-1", "budget-2"), erasure.copiedBudgetIds())
        val automationKey = TaskerKey.forApp(context, TASKER)
        assertTrue(TaskerKey.matches(context, automationKey))
        erasure.begin()
        assertTrue(erasure.pending)
        assertEquals(1, stopped)

        assertTrue(erasure.finish())

        assertEquals(emptyList<File>(), files.filter { it.exists() })
        assertEquals(emptySet<String>(), erasure.copiedBudgetIds())
        assertNull(WidgetSettings.accountName(context, widgetId = 7))
        assertNull(secrets.saved)
        assertFalse(TaskerKey.matches(context, automationKey))
        assertEquals(1, unlinked)
        assertFalse(erasure.pending)
        assertNull(copies.open("budget-1"))
        copies.install("budget-1", ByteArray(0)).close()
        assertEquals(setOf("budget-1"), erasure.copiedBudgetIds())
    }

    @Test
    fun anInterruptedEraseIsFinishedAtTheNextStartWithTheMainDatabase() {
        val database = context.getDatabasePath("tandem.db")
        val main = listOf(write(database.parentFile!!, "tandem.db"), write(database.parentFile!!, "tandem.db-wal"))
        val files = fillDevice() + main

        assertFalse(erasure.finishInterrupted())
        assertEquals(files, files.filter { it.exists() })

        erasure.begin()
        assertTrue(erasure().finishInterrupted())

        assertEquals(emptyList<File>(), files.filter { it.exists() })
        assertFalse(erasure.pending)
    }

    @Test
    fun whatCantBeForgottenIsTriedAgain() {
        fillDevice()
        secrets.fails = true
        erasure.begin()

        assertFalse(erasure.finish())
        assertTrue(erasure.pending)

        secrets.fails = false
        assertTrue(erasure.finish())
        assertFalse(erasure.pending)
    }

    @Test
    fun theMarkStaysUntilEveryWatchIsUnlinked() {
        unlinks = false
        erasure.begin()

        assertFalse(erasure.finish())
        assertTrue(erasure.pending)

        unlinks = true
        assertTrue(erasure.finish())
    }

    @Test
    fun aKeyThatCantBeDeletedHoldsNothingUp() {
        fillDevice()
        secrets.keyStays = true
        erasure.begin()

        assertTrue(erasure.finish())
        assertFalse(erasure.pending)
    }

    @Test
    fun theDatabaseIsDeletedOnlyOnceForAnErase() {
        secrets.fails = true
        erasure.begin()
        erasure.finishInterrupted()
        val rebuilt = write(context.getDatabasePath("tandem.db").parentFile!!, "tandem.db")

        assertTrue(erasure().finishInterrupted())

        assertTrue(rebuilt.exists())
        assertTrue(erasure.pending)
        erasure.begin()
        erasure().finishInterrupted()
        assertFalse("a new erase starts over", rebuilt.exists())
    }

    @Test
    fun leftoversAreRememberedOutsideTheDatabase() {
        assertFalse(erasure.leftoversChecked)
        erasure.leftoversChecked = true
        context.deleteDatabase("tandem.db")
        assertTrue(erasure().leftoversChecked)
    }

    @Test
    fun aCancelledEraseLeavesEverything() {
        val files = fillDevice()
        erasure.begin()
        erasure.cancel()

        erasure.finishInterrupted()

        assertEquals(files, files.filter { it.exists() })
    }
}
