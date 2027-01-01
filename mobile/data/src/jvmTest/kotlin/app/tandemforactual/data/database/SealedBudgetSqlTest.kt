package app.tandemforactual.data.database

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SealedBudgetSqlTest {
    private val directory: File = createTempDirectory("sealed").toFile()
    private val keys = mutableMapOf<String, String>()

    private fun open(
        file: File,
        rawKey: String = "",
    ) = ActualDatabase(FakeCipherDriver(BundledSQLiteDriver(), rawKey, keys).open(file.path))

    @Test
    fun exportsBetweenPlainAndSealedCopiesUnderTheRawKey() {
        assertEquals("x'00ff10'", SealedBudgetSql.rawKey(byteArrayOf(0, -1, 16)))
        val plain = open(directory.resolve("plain.sqlite"))
        plain.execute("CREATE TABLE t (v TEXT)")
        plain.execute("INSERT INTO t VALUES ('kept')")
        val sealedPath = directory.resolve("sealed.sqlite")
        SealedBudgetSql.exportSealed(plain, sealedPath.path, byteArrayOf(1, 2))
        plain.close()
        assertEquals("x'0102'", keys[sealedPath.path])
        assertFailsWith<IllegalStateException> { open(sealedPath, "x'00'") }

        val sealed = open(sealedPath, "x'0102'")
        val backup = directory.resolve("backup.sqlite")
        SealedBudgetSql.exportPlain(sealed, backup.path)
        sealed.close()
        assertEquals("", keys[backup.path])
        val restored = ActualDatabase(BundledSQLiteDriver().open(backup.path))
        assertEquals("kept", restored.first("SELECT v FROM t")!!["v"])
        restored.close()
    }

    @Test
    fun filesThatCantSealKeepThePlainDefaults() {
        val retired = mutableListOf<String>()
        val files =
            object : ActualBudgetFiles {
                override fun open(budgetId: String): ActualDatabase? = null

                override fun install(
                    budgetId: String,
                    bytes: ByteArray,
                ): ActualDatabase = error("unused")

                override fun remove(budgetId: String) = Unit

                override fun snapshot(
                    budgetId: String,
                    write: (path: String) -> Unit,
                ): ByteArray = ByteArray(0)

                override fun retire(
                    budgetId: String,
                    label: String,
                ) {
                    retired += label
                }
            }
        files.spoiled.discard("b")
        files.spoiled.setAside("b", "reset-1")
        files.spoiled.forgetNotice("b")
        assertEquals(listOf("reset-1"), retired)
        assertTrue(files.spoiled.notices.isEmpty())
        assertFalse(files.canSeal)
        assertNull(files.sealedKeyInfo("b"))
        assertTrue(files.setAsideCopies("b").isEmpty())
        assertTrue(files.budgetIds.isEmpty())
        assertNull(files.openSealed("b", ByteArray(0)))
        assertFailsWith<UnsupportedOperationException> { files.installSealed("b", ByteArray(0), ByteArray(0), "") }
        val db = ActualDatabase(BundledSQLiteDriver().open(directory.resolve("live.sqlite").path))
        db.execute("CREATE TABLE t (v INTEGER)")
        val copy = directory.resolve("copy.sqlite")
        files.exportPlain("b", db, copy.path)
        db.close()
        assertEquals(true, copy.isFile)
    }

    @Test
    fun stagedFilesFallBackToTheByteVersionsAndAreDeleted() {
        val installed = mutableListOf<ByteArray>()
        val files =
            object : ActualBudgetFiles {
                override fun open(budgetId: String): ActualDatabase? = null

                override fun install(
                    budgetId: String,
                    bytes: ByteArray,
                ): ActualDatabase {
                    installed += bytes
                    throw IllegalStateException("installed")
                }

                override fun installSealed(
                    budgetId: String,
                    bytes: ByteArray,
                    key: ByteArray,
                    keyInfo: String,
                ): ActualDatabase {
                    installed += bytes + key
                    throw IllegalStateException("sealed")
                }

                override fun remove(budgetId: String) = Unit

                override fun snapshot(
                    budgetId: String,
                    write: (path: String) -> Unit,
                ): ByteArray = ByteArray(0)

                override fun retire(
                    budgetId: String,
                    label: String,
                ) = Unit
            }
        val scratch = File(files.scratchDirectory, "tandem-scratch-test.bin")
        assertTrue(File(files.scratchDirectory).isDirectory)

        scratch.writeBytes(byteArrayOf(1, 2))
        assertFailsWith<IllegalStateException> { files.installFile("b", scratch.path) }
        assertFalse(scratch.exists())
        scratch.writeBytes(byteArrayOf(3))
        assertFailsWith<IllegalStateException> { files.installFile("b", scratch.path, SealedKey(byteArrayOf(9), "info")) }
        assertFalse(scratch.exists())
        assertEquals(listOf(listOf<Byte>(1, 2), listOf<Byte>(3, 9)), installed.map { it.toList() })
    }
}
