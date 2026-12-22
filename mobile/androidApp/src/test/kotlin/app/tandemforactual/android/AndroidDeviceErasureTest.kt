package app.tandemforactual.android

import android.content.Context
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.AndroidActualBudgetFiles
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.QueuedWebDavBackup
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AndroidDeviceErasureTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val copies = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
    private val secrets = Secrets()
    private val erasure = AndroidDeviceErasure(context, listOf(secrets))

    private class Secrets : DeviceCredentialStore {
        var saved: String? = "budget"
        var fails = false

        override fun read(): String? = saved

        override fun write(value: String) {
            saved = value
        }

        override fun clear() {
            check(!fails) { "Keystore busy" }
            saved = null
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
            write(File(noBackup, "inbox"), "budget-2.inbox"),
            write(databases, "budget-0a1b.db"),
            write(databases, "budget-0a1b.db-wal"),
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
        erasure.begin()
        assertTrue(erasure.pending)

        assertTrue(erasure.finish())

        assertEquals(emptyList<File>(), files.filter { it.exists() })
        assertEquals(emptySet<String>(), erasure.copiedBudgetIds())
        assertNull(WidgetSettings.accountName(context, widgetId = 7))
        assertNull(secrets.saved)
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

        erasure.finishInterrupted()
        assertEquals(files, files.filter { it.exists() })

        erasure.begin()
        AndroidDeviceErasure(context, listOf(secrets)).finishInterrupted()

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
    fun aCancelledEraseLeavesEverything() {
        val files = fillDevice()
        erasure.begin()
        erasure.cancel()

        erasure.finishInterrupted()

        assertEquals(files, files.filter { it.exists() })
    }
}
