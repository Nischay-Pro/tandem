package app.tandemforactual.data.database

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import java.io.File
import kotlin.concurrent.thread
import kotlin.reflect.KClass
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SealedAndroidBudgetFilesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val root = context.noBackupFilesDir.resolve("actual")
    private val keys = mutableMapOf<String, String>()
    private val key = byteArrayOf(1, 2, 3)
    private val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver()) { FakeCipherDriver(AndroidSQLiteDriver(), it, keys) }

    private fun sqlite(marker: String): ByteArray {
        val file = context.cacheDir.resolve("source-$marker.sqlite").apply { delete() }
        val db = ActualDatabase(AndroidSQLiteDriver().open(file.path))
        db.execute("CREATE TABLE t (v TEXT)")
        db.execute("INSERT INTO t VALUES (?)", marker)
        db.close()
        return file.readBytes()
    }

    private fun backup(name: String) = File(root, "backups/$name")

    @Test
    fun startupRemovesAbandonedPlaintextStagingFilesAndSidecars() {
        root.mkdirs()
        val scratch =
            root
                .resolve("scratch/earlier-run")
                .apply { mkdirs() }
                .resolve("budget.sqlite")
                .apply { writeText("decrypted") }
        val backupFiles =
            listOf("backup-picked-1", "backup-unsealed-1", "backup-database-1").map {
                scratch.resolveSibling(it).apply { writeText("decrypted") }
            }
        val staging = root.resolve("interrupted.sqlite.staging").apply { writeText("decrypted") }
        val journal = File(staging.path + "-journal").apply { writeText("journal") }
        val snapshot = root.resolve("interrupted.sqlite.snapshot.staging").apply { writeText("decrypted") }

        AndroidActualBudgetFiles(context, AndroidSQLiteDriver()) { FakeCipherDriver(AndroidSQLiteDriver(), it, keys) }

        assertFalse(scratch.exists())
        assertTrue(backupFiles.none { it.exists() })
        assertFalse(staging.exists())
        assertFalse(journal.exists())
        assertFalse(snapshot.exists())
    }

    @Test
    fun anEncryptedCopyWithoutItsKeyDetailsIsStillSeen() {
        files.installSealed("budget-9", sqlite("kept"), key, "info").close()
        assertTrue(File(root, "budget-9.sqlite.key").delete())

        assertEquals("", files.sealedKeyInfo("budget-9"))

        files.spoiled.setAside("budget-9", "reset-9")
        assertNull(files.sealedKeyInfo("budget-9"))
        assertTrue(backup("budget-9-reset-9.sqlite").isFile)
    }

    @Test
    fun settingACopyAsideNeverPartsItFromItsKeyDetails() {
        files.installSealed("budget-7", sqlite("kept"), key, "info").close()
        val blocker = backup("budget-7-reset-1.sqlite.key/blocker").apply { parentFile!!.mkdirs() }
        blocker.writeText("in the way")

        assertFailsWith<java.io.IOException> { files.retire("budget-7", "reset-1") }

        assertEquals("info", files.sealedKeyInfo("budget-7"))
        assertFalse(backup("budget-7-reset-1.sqlite").exists())
    }

    @Test
    fun keyDetailsAreNeverReadInTheMiddleOfAnInstall() {
        var seen: String? = null
        var waited = false
        lateinit var reader: Thread
        lateinit var installing: AndroidActualBudgetFiles
        installing =
            AndroidActualBudgetFiles(context, AndroidSQLiteDriver()) { rawKey ->
                // The plaintext is opened to be sealed, with the install under way.
                if (rawKey.isEmpty()) {
                    reader = thread { seen = installing.sealedKeyInfo("budget-8") }
                    reader.join(200)
                    waited = reader.isAlive
                }
                FakeCipherDriver(AndroidSQLiteDriver(), rawKey, keys)
            }

        installing.installSealed("budget-8", sqlite("kept"), key, "info").close()
        reader.join()

        assertTrue(waited)
        assertEquals("info", seen)
    }

    @Test
    fun keepsEncryptedBudgetsSealedThroughInstallBackupAndRetire() {
        assertTrue(files.canSeal)
        val installed = files.installSealed("budget-1", sqlite("first"), key, "info")
        assertEquals("first", installed.first("SELECT v FROM t")!!["v"])
        val copy = files.snapshot("budget-1") { path -> files.exportPlain("budget-1", installed, path) }
        installed.close()
        assertTrue(copy.isNotEmpty())
        assertNull(files.open("budget-1"))
        assertEquals("info", files.sealedKeyInfo("budget-1"))
        assertNull(files.openSealed("missing", key))

        files.retire("budget-1", "reset-1")
        assertNull(files.sealedKeyInfo("budget-1"))
        assertTrue(backup("budget-1-reset-1.sqlite.key").isFile)
        listOf("reset-2", "reset-3", "reset-4").forEach {
            files.installSealed("budget-1", sqlite("second"), key, "info").close()
            files.retire("budget-1", it)
        }
        assertFalse(backup("budget-1-reset-1.sqlite.key").exists())
        assertEquals(3, files.setAsideCopies("budget-1").size)
        val setAside = files.setAsideCopies("budget-1").first()
        assertEquals("info", setAside.keyInfo)
        setAside.open(key).run {
            assertEquals("second", first("SELECT v FROM t")!!["v"])
            close()
        }
        files.remove("budget-1")
        assertTrue(files.setAsideCopies("budget-1").isEmpty())
        assertFalse(backup("budget-1-reset-4.sqlite").exists())
    }

    @Test
    fun aSecondObjectLeavesARunningDownloadAloneAndTwoDownloadsDontShareAFile() {
        val running = File(files.scratchDirectory, "download-1").apply { writeText("half a download") }
        val earlier =
            root
                .resolve("scratch/earlier-run")
                .apply { mkdirs() }
                .resolve("download-0")
                .apply { writeText("old") }

        val second = AndroidActualBudgetFiles(context, AndroidSQLiteDriver()) { FakeCipherDriver(AndroidSQLiteDriver(), it, keys) }

        assertEquals("half a download", running.readText())
        assertFalse(earlier.exists())
        assertEquals(files.scratchDirectory, second.scratchDirectory)
        files.install("budget-4", sqlite("a")).close()
        second.install("budget-4", sqlite("b")).close()
        assertEquals("half a download", running.readText())
    }

    @Test
    fun anExportThatFailsIsReportedAsAStorageFailureAndKeepsTheOldCopy() {
        files.install("budget-5", sqlite("old")).close()
        val blocker = root.resolve("budget-5.sqlite.sealed.new").apply { mkdirs() }
        blocker.resolve("child").writeText("x")
        val staged = File(files.scratchDirectory, "budget-5.sqlite").apply { writeBytes(sqlite("new")) }

        assertFailsWith<java.io.IOException> { files.installFile("budget-5", staged.path, SealedKey(key, "info")) }

        assertEquals("old", files.open("budget-5")!!.first("SELECT v FROM t")!!["v"])
        assertFalse(staged.exists())
    }

    private fun brokenAfterTheExport(onExport: () -> Unit) =
        AndroidActualBudgetFiles(context, AndroidSQLiteDriver()) { rawKey ->
            val inner = FakeCipherDriver(AndroidSQLiteDriver(), rawKey, keys)
            object : SQLiteDriver {
                override fun open(fileName: String): SQLiteConnection {
                    val connection = inner.open(fileName)
                    return object : SQLiteConnection by connection {
                        override fun prepare(sql: String): SQLiteStatement =
                            connection.prepare(sql).also { if (sql.startsWith("PRAGMA tandem_export.")) onExport() }
                    }
                }
            }
        }

    private fun <T : Throwable> assertSealFailureKeepsTheOldCopy(
        budgetId: String,
        error: () -> Throwable,
        expected: KClass<T>,
    ) {
        val failing = brokenAfterTheExport { throw error() }
        failing.install(budgetId, sqlite("old")).close()
        val staged = File(failing.scratchDirectory, "$budgetId.sqlite").apply { writeBytes(sqlite("new")) }

        assertFailsWith(expected) { failing.installFile(budgetId, staged.path, SealedKey(key, "info")) }

        assertEquals(emptyList(), root.list().orEmpty().filter { it.contains(".new") || it.endsWith(".previous") || it.endsWith(".next") })
        assertEquals("old", failing.open(budgetId)!!.first("SELECT v FROM t")!!["v"])
    }

    @Test
    fun anyFailureAfterTheExportDeletesThePartialFileAndKeepsTheOldCopy() {
        assertSealFailureKeepsTheOldCopy("budget-6", { IllegalStateException("broken") }, IllegalStateException::class)
        assertSealFailureKeepsTheOldCopy("budget-7", { androidx.sqlite.SQLiteException("broken") }, java.io.IOException::class)
        assertSealFailureKeepsTheOldCopy(
            "budget-8",
            { android.database.sqlite.SQLiteFullException("disk full") },
            java.io.IOException::class,
        )
    }

    @Test
    fun aFailingRenameWhileSealingIsAStorageFailureAndLeavesNothingPartial() {
        val blocked = "budget-9.sqlite.sealed"
        val noSealedFile =
            brokenAfterTheExport {
                root
                    .resolve(blocked)
                    .apply { mkdirs() }
                    .resolve("child")
                    .writeText("x")
            }
        noSealedFile.install("budget-9", sqlite("old")).close()
        val first = File(noSealedFile.scratchDirectory, "budget-9.sqlite").apply { writeBytes(sqlite("new")) }
        assertFailsWith<java.io.IOException> { noSealedFile.installFile("budget-9", first.path, SealedKey(key, "info")) }
        assertEquals(emptyList(), root.list().orEmpty().filter { it.endsWith(".new") || it.endsWith(".next") })

        val noKeyFile =
            brokenAfterTheExport {
                root
                    .resolve("budget-10.sqlite.key")
                    .apply { mkdirs() }
                    .resolve("child")
                    .writeText("x")
            }
        val second = File(noKeyFile.scratchDirectory, "budget-10.sqlite").apply { writeBytes(sqlite("new")) }
        assertFailsWith<java.io.IOException> { noKeyFile.installFile("budget-10", second.path, SealedKey(key, "info")) }
        assertEquals(emptyList(), root.list().orEmpty().filter { it.endsWith(".new") || it.endsWith(".next") })
    }

    @Test
    fun sealsAStagedFileAndDeletesIt() {
        val staged = File(files.scratchDirectory, "budget-3.sqlite").apply { writeBytes(sqlite("staged")) }
        assertTrue(files.scratchDirectory.startsWith(root.resolve("scratch").path))

        val sealed = files.installFile("budget-3", staged.path, SealedKey(key, "info"))
        assertEquals("staged", sealed.first("SELECT v FROM t")!!["v"])
        sealed.close()

        assertFalse(staged.exists())
        assertNull(files.open("budget-3"))
        assertEquals("info", files.sealedKeyInfo("budget-3"))
    }

    @Test
    fun filesWithoutSealingCantOpenAnEncryptedCopy() {
        files.installSealed("budget-2", sqlite("old"), key, "info").close()
        val plainOnly = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
        assertFailsWith<IllegalStateException> { plainOnly.openSealed("budget-2", key) }
    }
}
