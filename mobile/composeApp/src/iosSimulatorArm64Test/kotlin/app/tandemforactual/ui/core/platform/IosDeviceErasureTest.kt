package app.tandemforactual.ui.core.platform

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory

@OptIn(ExperimentalForeignApi::class)
class IosDeviceErasureTest {
    private val files = NSFileManager.defaultManager
    private val support = NSTemporaryDirectory() + "erase-${Uuid.random()}"
    private val shared = "$support-shared"
    private var secretsForgotten = 0
    private var secretsFail = false
    private val erasure =
        IosDeviceErasure(support, shared = { listOf(shared) }) {
            if (!secretsFail) secretsForgotten += 1
            !secretsFail
        }

    @AfterTest
    fun removeFiles() {
        listOf(support, shared).forEach { files.removeItemAtPath(it, error = null) }
    }

    private fun write(path: String): String {
        files.createDirectoryAtPath(path.substringBeforeLast('/'), true, null, null)
        check(files.createFileAtPath(path, contents = null, attributes = null))
        return path
    }

    private fun fillDevice(): List<String> =
        listOf(
            "actual/budget-1.sqlite",
            "actual/budget-1.sqlite-wal",
            "actual/budget-2.sqlite.sealed",
            "actual/budget-2.sqlite.key",
            "actual/backups/budget-1-reset-1.sqlite",
            "actual/scratch/earlier-run/backup-picked-1",
            "actual/scratch/earlier-run/backup-unsealed-1",
            "actual/scratch/earlier-run/backup-database-1",
            "inbox/budget-2.inbox",
            "automatic-backup-upload/backup",
            "bank-icons/bank.example.png",
            "crash-reports/crash-1.txt",
            "budget-0A1B.db",
            "budget-0A1B.db-shm",
        ).map { write("$support/$it") } + write(shared)

    private fun List<String>.left() = filter { files.fileExistsAtPath(it) }

    @Test
    fun finishingLeavesNoFileOfAnyBudgetAndKeepsTheFolderInUse() {
        val everything = fillDevice()
        assertEquals(setOf("budget-1", "budget-2"), erasure.copiedBudgetIds())
        erasure.begin()

        assertTrue(erasure.finish())

        assertEquals(emptyList(), everything.left())
        assertEquals(1, secretsForgotten)
        assertFalse(erasure.pending)
        assertTrue(files.fileExistsAtPath("$support/actual"))
    }

    @Test
    fun anInterruptedEraseIsFinishedAtTheNextStartWithTheMainDatabase() {
        val everything = fillDevice() + write("$support/tandem.db") + write("$support/tandem.db-wal")

        assertFalse(erasure.finishInterrupted())
        assertEquals(everything, everything.left())

        erasure.begin()
        assertTrue(erasure.finishInterrupted())

        assertEquals(emptyList(), everything.left())
        assertFalse(erasure.pending)
    }

    @Test
    fun theDatabaseIsDeletedOnlyOnceForAnErase() {
        write("$support/tandem.db")
        secretsFail = true
        erasure.begin()
        erasure.finishInterrupted()
        val rebuilt = write("$support/tandem.db")

        assertTrue(erasure.finishInterrupted())

        assertEquals(listOf(rebuilt), listOf(rebuilt).left())
        assertTrue(erasure.pending)
    }

    @Test
    fun whatCantBeForgottenIsTriedAgain() {
        fillDevice()
        assertFalse(erasure.leftoversChecked)
        erasure.leftoversChecked = true
        assertTrue(erasure.leftoversChecked)
        secretsFail = true
        erasure.begin()

        assertFalse(erasure.finish())
        assertTrue(erasure.pending)

        secretsFail = false
        assertTrue(erasure.finish())
    }
}
