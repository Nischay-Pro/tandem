package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ActualDatabaseTest {
    private fun tempFile(name: String) = File.createTempFile(name, ".sqlite").apply { delete() }

    @Test
    fun opensInWalModeAndCheckpointsOnClose() {
        val file = tempFile("wal")
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        assertEquals("wal", db.first("PRAGMA journal_mode")!!.values.first())
        db.execute("CREATE TABLE t (id TEXT PRIMARY KEY, v INTEGER NOT NULL)")
        db.execute("INSERT INTO t VALUES (?, ?)", "a", 1)
        val copy = tempFile("copy")
        db.execute("VACUUM INTO ?", copy.path)
        assertContentEquals(byteArrayOf(1, 1), copy.readBytes().copyOfRange(18, 20))
        db.close()
        db.close()
        assertFalse(File(file.path + "-wal").exists())
        val reopened = ActualDatabase(BundledSQLiteDriver().open(file.path))
        assertEquals(1L, reopened.first("SELECT v FROM t WHERE id = ?", "a")!!["v"])
        reopened.close()
        file.delete()
        copy.delete()
    }

    @Test
    fun opensAnUnreadableFileAndFailsOnItsFirstQuery() {
        val file = tempFile("junk").apply { writeText("not a database") }
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        assertFailsWith<Exception> { db.first("SELECT count(*) AS tables FROM sqlite_master") }
        db.close()
        file.delete()
    }

    @Test
    fun reusesStatementsAfterFailuresAndEviction() {
        val db = ActualDatabase(BundledSQLiteDriver().open(":memory:"))
        db.execute("CREATE TABLE t (id TEXT PRIMARY KEY, v INTEGER NOT NULL)")
        db.execute("INSERT INTO t VALUES (?, ?)", "a", 1)
        assertFailsWith<Exception> { db.execute("INSERT INTO t VALUES (?, ?)", "a", 2) }
        db.execute("INSERT INTO t VALUES (?, ?)", "b", 2)
        repeat(40) { db.query("SELECT $it AS n, v FROM t WHERE id = ?", "a") }
        assertEquals(listOf(1L, 2L), db.query("SELECT v FROM t ORDER BY id").map { it["v"] })
        assertEquals(1L, db.first("SELECT v FROM t WHERE id = ?", "a")!!["v"])
        assertEquals(null, db.first("SELECT v FROM t WHERE id = ?", "missing"))
        db.close()
    }
}
