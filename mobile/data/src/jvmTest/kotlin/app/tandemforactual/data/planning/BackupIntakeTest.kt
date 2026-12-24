package app.tandemforactual.data.planning

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BackupIntakeTest {
    private val scratch = createTempDirectory("intake-scratch").toFile()
    private val bytes = ByteArray(200_000) { (it % 251).toByte() }

    @AfterTest
    fun cleanUp() {
        scratch.deleteRecursively()
    }

    @Test
    fun pickedBytesAreWrittenToAFileThatIsDiscardedWhenDone() {
        val copied = assertIs<PickedBackup.Copied>(BackupIntake.copy(bytes, scratch.path))
        assertContentEquals(bytes, File(copied.path).readBytes())
        assertEquals(listOf(File(copied.path).name), scratch.list()?.toList())
        BackupArchive.discard(copied.path)
        assertFalse(File(copied.path).exists())
        assertTrue(BackupIntake.temporaryDirectory.isNotEmpty())
    }

    @Test
    fun aFileTheStorageCantHoldOrCantBeWrittenLeavesNothing() {
        assertEquals(PickedBackup.NotEnoughStorage, BackupIntake.copy(bytes, scratch.path, free = bytes.size - 1L))
        val blocker = File(scratch, "blocker").also { it.writeText("x") }
        assertEquals(PickedBackup.Unreadable, BackupIntake.copy(bytes, File(blocker, "inside").path))
        val barelyEnough = BackupIntake.copy(bytes, File(blocker, "inside").path, free = bytes.size.toLong())
        assertEquals(PickedBackup.NotEnoughStorage, barelyEnough)
        assertEquals(listOf("blocker"), scratch.list()?.toList())
    }
}
