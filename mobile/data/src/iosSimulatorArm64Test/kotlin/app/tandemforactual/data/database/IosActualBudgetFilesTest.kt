package app.tandemforactual.data.database

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
class IosActualBudgetFilesTest {
    private fun sqlite(value: Long): ByteArray {
        val path = NSTemporaryDirectory() + "source-${Uuid.random()}.sqlite"
        val db = ActualDatabase(BundledSQLiteDriver().open(path))
        db.execute("CREATE TABLE t (v INTEGER)")
        db.execute("INSERT INTO t VALUES (?)", value)
        db.close()
        val data = checkNotNull(NSData.dataWithContentsOfFile(path))
        val bytes = ByteArray(data.length.toInt())
        bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        NSFileManager.defaultManager.removeItemAtPath(path, error = null)
        return bytes
    }

    @Test
    @OptIn(BetaInteropApi::class)
    fun startupRemovesAbandonedPlaintextStagingFilesAndSidecars() {
        val fileManager = NSFileManager.defaultManager
        val root = encryptedTandemDatabasePath("actual")
        check(fileManager.createDirectoryAtPath(root, true, null, null))
        val staging = "$root/interrupted-${Uuid.random()}.sqlite.staging"
        check(NSString.create(string = "decrypted").writeToFile(staging, true, NSUTF8StringEncoding, null))
        check(NSString.create(string = "journal").writeToFile("$staging-journal", true, NSUTF8StringEncoding, null))

        IosActualBudgetFiles()

        assertFalse(fileManager.fileExistsAtPath(staging))
        assertFalse(fileManager.fileExistsAtPath("$staging-journal"))
    }

    @Test
    fun anUnreadableCopyIsSetAsideBesideTheEarlierOnesAndNoted() {
        val files = IosActualBudgetFiles()
        val id = "ios-${Uuid.random()}"
        files.install(id, sqlite(1)).close()
        files.retire(id, "reset-1000")
        files.install(id, sqlite(2)).close()

        files.spoiled.setAside(id, "reset-2000")

        assertEquals(2, files.setAsideCopies(id).size)
        assertNull(files.open(id))
        assertTrue(id in files.spoiled.notices)
        files.install(id, sqlite(3)).close()
        files.spoiled.discard(id)
        assertNull(files.open(id))
        assertEquals(2, files.setAsideCopies(id).size)
        files.install(id, sqlite(5)).close()
        files.retire(id, "reset-2500")
        files.install(id, sqlite(6)).close()
        files.retire(id, "reset-2600")
        assertEquals(3, files.setAsideCopies(id).size)
        files.spoiled.forgetNotice(id)
        assertFalse(id in files.spoiled.notices)
        files.remove(id)
        assertTrue(files.setAsideCopies(id).isEmpty())
    }

    @Test
    fun theCopyJustSetAsideStaysEvenWithTheClockSetBack() {
        val files = IosActualBudgetFiles()
        val id = "ios-${Uuid.random()}"
        listOf(5L to "reset-5000", 6L to "reset-6000", 7L to "reset-7000", 1L to "reset-1000").forEach { (value, label) ->
            files.install(id, sqlite(value)).close()
            files.retire(id, label)
        }

        val kept =
            files.setAsideCopies(id).map { copy ->
                val db = copy.open(null)
                db.first("SELECT v FROM t")!!["v"].also { db.close() }
            }
        assertEquals(setOf<Any?>(1L, 6L, 7L), kept.toSet())
        files.remove(id)
    }

    @Test
    fun keepsOneProtectedActualDatabasePerBudget() {
        val files = IosActualBudgetFiles()
        val id = "ios-${Uuid.random()}"
        assertNull(files.open(id))
        files.install(id, sqlite(1)).close()
        val first = checkNotNull(files.open(id))
        assertEquals(1L, first.first("SELECT v FROM t")!!["v"])
        first.close()
        files.install(id, sqlite(2)).close()
        val second = checkNotNull(files.open(id))
        assertEquals(2L, second.first("SELECT v FROM t")!!["v"])
        second.close()
        files.retire(id, "reset-1")
        assertNull(files.open(id))
        assertTrue(id in files.budgetIds, "a set aside copy counts too")
        val setAside = files.setAsideCopies(id).single()
        assertNull(setAside.keyInfo)
        val kept = setAside.open(null)
        assertEquals(2L, kept.first("SELECT v FROM t")!!["v"])
        kept.close()
        files.remove(id)
        assertEquals(0, files.setAsideCopies(id).size)
        assertFailsWith<IllegalArgumentException> { files.install(id, ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { files.open("../other") }
    }
}
