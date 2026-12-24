package app.tandemforactual.data.database

import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AndroidActualBudgetFilesTest {
    private fun sqlite(value: Long): ByteArray {
        val context = RuntimeEnvironment.getApplication()
        val file = context.cacheDir.resolve("source-$value.sqlite").apply { delete() }
        val db =
            app.tandemforactual.data.actual
                .ActualDatabase(AndroidSQLiteDriver().open(file.path))
        db.execute("CREATE TABLE t (v INTEGER)")
        db.execute("INSERT INTO t VALUES (?)", value)
        db.close()
        return file.readBytes()
    }

    @Test
    fun movesAStagedFileIntoPlaceAsTheBudgetsCopy() {
        val context = RuntimeEnvironment.getApplication()
        val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
        val staged = java.io.File(files.scratchDirectory, "budget-6.sqlite").apply { writeBytes(sqlite(6)) }

        val installed = files.installFile("budget-6", staged.path, null)

        assertEquals(6L, installed.first("SELECT v FROM t")!!["v"])
        installed.close()
        assertEquals(false, staged.exists())
        assertEquals(true, context.noBackupFilesDir.resolve("actual/budget-6.sqlite").isFile)
        assertFailsWith<java.io.FileNotFoundException> { files.installFile("budget-6", staged.path, null) }
        assertEquals(true, context.noBackupFilesDir.resolve("actual/budget-6.sqlite").isFile)
    }

    @Test
    fun keepsOnePrivateActualDatabasePerBudget() {
        val context = RuntimeEnvironment.getApplication()
        val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
        assertNull(files.open("budget-1"))
        files.install("budget-1", sqlite(1)).close()
        val reopened = files.open("budget-1")!!
        assertEquals(1L, reopened.first("SELECT v FROM t")!!["v"])
        reopened.close()
        files.install("budget-1", sqlite(2)).close()
        val replaced = files.open("budget-1")!!
        assertEquals(2L, replaced.first("SELECT v FROM t")!!["v"])
        replaced.close()
        assertEquals(true, context.noBackupFilesDir.resolve("actual/budget-1.sqlite").isFile)
        files.remove("budget-1")
        assertNull(files.open("budget-1"))
        assertNull(files.open("budget-2"))
        files.install("budget-3", byteArrayOf()).close()
        files.retire("budget-3", "reset-1")
        assertNull(files.open("budget-3"))
        assertTrue(java.io.File(context.noBackupFilesDir, "actual/backups/budget-3-reset-1.sqlite").isFile)
        files.setAsideCopies("budget-3").single().run {
            assertNull(keyInfo)
            open(null).close()
        }
        files.retire("missing", "reset-2")
        val orphan = context.noBackupFilesDir.resolve("actual/budget-4.sqlite-journal").apply { writeBytes(byteArrayOf(9, 9, 9)) }
        val installed = files.install("budget-4", sqlite(4))
        assertEquals(false, orphan.exists())
        assertEquals(4L, installed.first("SELECT v FROM t")!!["v"])
        installed.close()
        assertFailsWith<IllegalArgumentException> { files.open("../other") }

        val live = files.install("budget-5", sqlite(5))
        val copy = files.snapshot("budget-5") { path -> live.execute("VACUUM INTO ?", path) }
        live.close()
        val restored = files.install("budget-6", copy)
        assertEquals(5L, restored.first("SELECT v FROM t")!!["v"])
        restored.close()
        assertFailsWith<IllegalStateException> { files.snapshot("budget-5") { error("disk full") } }

        files.install("budget-7", sqlite(7)).close()
        files.retire("budget-7", "reset-1")
        files.install("budget-7", sqlite(8)).close()
        files.retire("budget-7", "reset-2")
        assertEquals(false, java.io.File(context.noBackupFilesDir, "actual/backups/budget-7-reset-1.sqlite").exists())
        assertTrue(java.io.File(context.noBackupFilesDir, "actual/backups/budget-7-reset-2.sqlite").isFile)
        files.remove("budget-7")
        assertEquals(false, java.io.File(context.noBackupFilesDir, "actual/backups/budget-7-reset-2.sqlite").exists())
        assertEquals(false, files.canSeal)
        assertEquals(false, context.noBackupFilesDir.resolve("actual/budget-5.sqlite.snapshot.staging").exists())
    }
}
