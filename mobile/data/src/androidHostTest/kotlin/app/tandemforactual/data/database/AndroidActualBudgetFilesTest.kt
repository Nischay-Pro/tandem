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
    fun listsEveryBudgetWithACopyHereSetAsideOnesIncluded() {
        val files = AndroidActualBudgetFiles(RuntimeEnvironment.getApplication(), AndroidSQLiteDriver())
        files.install("household", sqlite(1)).close()
        files.install("holiday-fund", sqlite(2)).close()
        files.retire("holiday-fund", "reset-1000")

        assertEquals(setOf("household", "holiday-fund"), files.budgetIds)

        files.remove("holiday-fund")

        assertEquals(setOf("household"), files.budgetIds)
    }

    @Test
    fun anUnreadableCopyIsSetAsideBesideTheEarlierOnesAndNoted() {
        val files = AndroidActualBudgetFiles(RuntimeEnvironment.getApplication(), AndroidSQLiteDriver())
        files.install("rainy-day", sqlite(1)).close()
        files.retire("rainy-day", "reset-1000")
        files.install("rainy-day", sqlite(2)).close()

        files.spoiled.setAside("rainy-day", "reset-2000")

        assertEquals(2, files.setAsideCopies("rainy-day").size)
        assertEquals(null, files.open("rainy-day"))
        assertEquals(setOf("rainy-day"), files.spoiled.notices)
        assertEquals(setOf("rainy-day"), files.budgetIds)

        files.install("rainy-day", sqlite(3)).close()
        files.spoiled.discard("rainy-day")
        assertEquals(null, files.open("rainy-day"))
        assertEquals(2, files.setAsideCopies("rainy-day").size)

        files.install("rainy-day", sqlite(5)).close()
        files.retire("rainy-day", "reset-2500")
        files.install("rainy-day", sqlite(6)).close()
        files.retire("rainy-day", "reset-2600")
        assertEquals(3, files.setAsideCopies("rainy-day").size)

        files.spoiled.forgetNotice("rainy-day")
        assertEquals(emptySet(), files.spoiled.notices)
        files.install("rainy-day", sqlite(4)).close()
        files.spoiled.setAside("rainy-day", "reset-3000")
        files.remove("rainy-day")
        assertEquals(emptySet(), files.spoiled.notices)
        assertEquals(emptySet(), files.budgetIds)
    }

    @Test
    fun theCopyJustSetAsideStaysEvenWithTheClockSetBack() {
        val files = AndroidActualBudgetFiles(RuntimeEnvironment.getApplication(), AndroidSQLiteDriver())
        listOf("reset-5000", "reset-6000", "reset-7000", "reset-1000").forEach {
            files.install("clock", sqlite(1)).close()
            files.retire("clock", it)
        }

        val kept = RuntimeEnvironment.getApplication().noBackupFilesDir.resolve("actual/backups")
        assertEquals(
            listOf("clock-reset-1000.sqlite", "clock-reset-6000.sqlite", "clock-reset-7000.sqlite"),
            kept
                .list()
                .orEmpty()
                .filter { it.startsWith("clock-") }
                .sorted(),
        )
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
        assertFailsWith<java.io.IOException> { files.installFile("budget-6", staged.path, null) }
        assertEquals(true, context.noBackupFilesDir.resolve("actual/budget-6.sqlite").isFile)
    }

    @Test
    fun aStagedFileThatIsNotADatabaseLeavesTheOldCopyInPlace() {
        val context = RuntimeEnvironment.getApplication()
        val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
        files.install("budget-7", sqlite(7)).close()
        val staged = java.io.File(files.scratchDirectory, "garbage.sqlite").apply { writeText("this is not a database at all") }

        assertFailsWith<java.io.IOException> { files.installFile("budget-7", staged.path, null) }

        assertEquals(false, staged.exists())
        val kept = files.open("budget-7")!!
        assertEquals(7L, kept.first("SELECT v FROM t")!!["v"])
        kept.close()
        val missing = java.io.File(files.scratchDirectory, "missing.sqlite")
        assertFailsWith<java.io.IOException> { files.installFile("budget-7", missing.path, null) }
    }

    @Test
    fun theOldCopyComesBackWhenTheNewOneCantBeMovedIn() {
        val context = RuntimeEnvironment.getApplication()
        val actual = context.noBackupFilesDir.resolve("actual")
        val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
        files.install("budget-8", sqlite(8)).close()
        val staged = java.io.File(files.scratchDirectory, "new.sqlite").apply { writeBytes(sqlite(9)) }

        assertFailsWith<IllegalStateException> { files.installFile("budget-8", staged.path, SealedKey(ByteArray(32), "info")) }

        val kept = files.open("budget-8")!!
        assertEquals(8L, kept.first("SELECT v FROM t")!!["v"])
        kept.close()
        assertEquals(emptyList(), actual.list().orEmpty().filter { it.endsWith(".previous") })
        val blocker = actual.resolve("budget-8.sqlite.previous").apply { mkdirs() }
        blocker.resolve("child").writeText("x")
        val again = java.io.File(files.scratchDirectory, "again.sqlite").apply { writeBytes(sqlite(10)) }
        assertFailsWith<java.io.IOException> { files.installFile("budget-8", again.path, null) }
        val still = files.open("budget-8")!!
        assertEquals(8L, still.first("SELECT v FROM t")!!["v"])
        still.close()
    }

    @Test
    fun everyFileOfTheOldCopyComesBackWhenTheNewOneCantBeSealed() {
        val context = RuntimeEnvironment.getApplication()
        val actual = context.noBackupFilesDir.resolve("actual")
        val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
        files.install("budget-19", sqlite(19)).close()
        actual.resolve("budget-19.sqlite-wal").writeText("waiting changes")
        val staged = java.io.File(files.scratchDirectory, "sealed.sqlite").apply { writeBytes(sqlite(20)) }

        assertFailsWith<IllegalStateException> { files.installFile("budget-19", staged.path, SealedKey(ByteArray(32), "info")) }

        assertEquals(true, actual.resolve("budget-19.sqlite").isFile)
        assertEquals("waiting changes", actual.resolve("budget-19.sqlite-wal").readText())
        assertEquals(emptyList(), actual.list().orEmpty().filter { it.endsWith(".previous") })
    }

    @Test
    fun aFailureWhileSettingTheOldCopyAsideMovesTheMainFileBack() {
        val context = RuntimeEnvironment.getApplication()
        val actual = context.noBackupFilesDir.resolve("actual")
        val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
        files.install("budget-14", sqlite(14)).close()
        actual.resolve("budget-14.sqlite-wal").writeText("waiting changes")
        actual
            .resolve("budget-14.sqlite-wal.previous")
            .apply { mkdirs() }
            .resolve("child")
            .writeText("x")
        val staged = java.io.File(files.scratchDirectory, "next.sqlite").apply { writeBytes(sqlite(15)) }

        assertFailsWith<java.io.IOException> { files.installFile("budget-14", staged.path, null) }

        assertEquals(true, actual.resolve("budget-14.sqlite").isFile)
        assertEquals(false, actual.resolve("budget-14.sqlite.previous").exists())
        assertEquals("waiting changes", actual.resolve("budget-14.sqlite-wal").readText())
    }

    @Test
    fun aCopyLeftAsideByACrashComesBackAtStartupUnlessTheNewOneMadeIt() {
        val context = RuntimeEnvironment.getApplication()
        val actual = context.noBackupFilesDir.resolve("actual").apply { mkdirs() }
        actual.resolve("budget-11.sqlite.previous").writeBytes(sqlite(11))
        actual.resolve("budget-12.sqlite").writeBytes(sqlite(12))
        actual.resolve("budget-12.sqlite.previous").writeBytes(sqlite(13))

        val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())

        assertEquals(11L, files.open("budget-11")!!.first("SELECT v FROM t")!!["v"])
        assertEquals(12L, files.open("budget-12")!!.first("SELECT v FROM t")!!["v"])
        assertEquals(emptyList(), actual.list().orEmpty().filter { it.endsWith(".previous") })
    }

    @Test
    fun aRemovedBudgetDoesntComeBackFromAFileLeftAside() {
        val context = RuntimeEnvironment.getApplication()
        val actual = context.noBackupFilesDir.resolve("actual")
        val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
        files.install("budget-18", sqlite(18)).close()
        actual.resolve("budget-18.sqlite.previous").writeBytes(sqlite(19))
        actual.resolve("budget-18.sqlite-wal.previous").writeText("old")

        files.remove("budget-18")

        assertEquals(emptyList(), actual.list().orEmpty().filter { it.startsWith("budget-18") })
    }

    @Test
    fun anOldKeyIsKeptOnlyWithTheOldEncryptedCopy() {
        val context = RuntimeEnvironment.getApplication()
        val actual = context.noBackupFilesDir.resolve("actual").apply { mkdirs() }
        actual.resolve("budget-16.sqlite.sealed.previous").writeText("old copy")
        actual.resolve("budget-16.sqlite.key.previous").writeText("old key")
        actual.resolve("budget-17.sqlite.sealed").writeText("new copy")
        actual.resolve("budget-17.sqlite.key.previous").writeText("old key")

        AndroidActualBudgetFiles(context, AndroidSQLiteDriver())

        assertEquals("old key", actual.resolve("budget-16.sqlite.key").readText())
        assertEquals("old copy", actual.resolve("budget-16.sqlite.sealed").readText())
        assertEquals(false, actual.resolve("budget-17.sqlite.key").exists())
        assertEquals(emptyList(), actual.list().orEmpty().filter { it.endsWith(".previous") })
    }

    @Test
    fun aScratchFolderThatCantBeCreatedIsReported() {
        val context = RuntimeEnvironment.getApplication()
        val actual = context.noBackupFilesDir.resolve("actual").apply { mkdirs() }
        actual.resolve("scratch").deleteRecursively()
        actual.resolve("scratch").writeText("in the way")
        val files = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())

        assertFailsWith<IllegalStateException> { files.scratchDirectory }
        actual.resolve("scratch").delete()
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

        (1L..4L).forEach {
            files.install("budget-7", sqlite(it)).close()
            files.retire("budget-7", "reset-$it")
        }
        assertEquals(false, java.io.File(context.noBackupFilesDir, "actual/backups/budget-7-reset-1.sqlite").exists())
        assertTrue(java.io.File(context.noBackupFilesDir, "actual/backups/budget-7-reset-2.sqlite").isFile)
        assertEquals(3, files.setAsideCopies("budget-7").size)
        files.remove("budget-7")
        assertEquals(false, java.io.File(context.noBackupFilesDir, "actual/backups/budget-7-reset-2.sqlite").exists())
        assertEquals(false, files.canSeal)
        assertEquals(false, context.noBackupFilesDir.resolve("actual/budget-5.sqlite.snapshot.staging").exists())
    }
}
