package app.tandemforactual.data.planning

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSource
import kotlinx.io.asSource

class BackupIntakeTest {
    private val scratch = createTempDirectory("intake-scratch").toFile()
    private val bytes = ByteArray(200_000) { (it % 251).toByte() }

    @AfterTest
    fun cleanUp() {
        scratch.deleteRecursively()
    }

    private fun copy(
        size: Long? = bytes.size.toLong(),
        free: Long = Long.MAX_VALUE,
        source: RawSource = bytes.inputStream().asSource(),
        directory: String = scratch.path,
        limit: Long = 1L shl 20,
        progress: (Long) -> Unit = {},
        cancelled: () -> Boolean = { false },
    ) = BackupIntake.copy(source, size, directory, free, limit, progress, cancelled)

    @Test
    fun aPickedFileIsCopiedChunkByChunkAndDiscardedWhenDone() {
        val copied = assertIs<PickedBackup.Copied>(copy())
        assertContentEquals(bytes, File(copied.path).readBytes())
        assertEquals(listOf(File(copied.path).name), scratch.list()?.toList())
        BackupArchive.discard(copied.path)
        assertTrue(BackupIntake.temporaryDirectory.isNotEmpty())
        assertFalse(File(copied.path).exists())
        assertContentEquals(bytes, File(assertIs<PickedBackup.Copied>(copy(size = null)).path).readBytes())
        val byDefaults = assertIs<PickedBackup.Copied>(BackupIntake.copy(bytes.inputStream().asSource(), null, scratch.path))
        assertContentEquals(bytes, File(byDefaults.path).readBytes())
    }

    @Test
    fun aFileTheStorageCantHoldIsRefusedBeforeCopying() {
        assertEquals(PickedBackup.NotEnoughStorage, copy(free = bytes.size - 1L))
        assertEquals(emptyList(), scratch.list()?.toList())
    }

    @Test
    fun aProviderStatingTooBigASizeDoesNotMakeAValidFileTooLarge() {
        val copied = assertIs<PickedBackup.Copied>(copy(size = 5L shl 20))
        assertContentEquals(bytes, File(copied.path).readBytes())
    }

    @Test
    fun progressIsReportedAboutEveryMegabyteAndACancelStopsTheCopyAndLeavesNothing() {
        val big = ByteArray(3 shl 20)
        val seen = mutableListOf<Long>()
        val copied =
            assertIs<PickedBackup.Copied>(
                copy(big.size.toLong(), source = big.inputStream().asSource(), limit = 4L shl 20, progress = { seen += it }),
            )
        assertEquals(0L, seen.first())
        assertEquals(big.size.toLong(), File(copied.path).length())
        assertTrue(seen.size in 3..5)
        var chunks = 0
        assertEquals(PickedBackup.Cancelled, copy(size = null, source = big.inputStream().asSource(), cancelled = { ++chunks > 2 }))
        assertEquals(listOf(File(copied.path).name), scratch.list()?.toList())
    }

    @Test
    fun aFileThatTurnsOutBiggerThanTheLimitIsStoppedAndLeavesNothing() {
        val endless =
            object : RawSource {
                override fun readAtMostTo(
                    sink: Buffer,
                    byteCount: Long,
                ): Long {
                    sink.write(ByteArray(byteCount.toInt()))
                    return byteCount
                }

                override fun close() = Unit
            }
        assertEquals(PickedBackup.TooLarge, copy(size = null, source = endless, limit = 300_000))
        assertEquals(emptyList(), scratch.list()?.toList())
    }

    @Test
    fun anyFailureWhileCopyingLeavesNoFileBehind() {
        assertFailsWith<IllegalStateException> { copy(progress = { error("boom") }) }
        assertEquals(emptyList(), scratch.list()?.toList())
    }

    @Test
    fun aSourceThatFailsOrAFolderThatCantBeWrittenLeavesNothing() {
        val failing =
            object : RawSource {
                override fun readAtMostTo(
                    sink: Buffer,
                    byteCount: Long,
                ): Long = throw IOException("gone")

                override fun close() = Unit
            }
        assertEquals(PickedBackup.Unreadable, copy(source = failing))
        val blocker = File(scratch, "blocker").also { it.writeText("x") }
        assertEquals(PickedBackup.Unreadable, copy(directory = File(blocker, "inside").path))
        assertEquals(PickedBackup.NotEnoughStorage, copy(size = null, free = 1L, directory = File(blocker, "inside").path))
        assertEquals(listOf("blocker"), scratch.list()?.toList())
    }

    @Test
    fun anAppCopyIsMovedIntoTheScratchFolder() {
        val other = createTempDirectory("intake-other").toFile()
        try {
            val file = File(other, "copy.zip").also { it.writeBytes(bytes) }
            val taken = assertIs<PickedBackup.Copied>(BackupIntake.take(file.path, scratch.path))
            assertFalse(file.exists())
            assertContentEquals(bytes, File(taken.path).readBytes())
            assertEquals(PickedBackup.Unreadable, BackupIntake.take(file.path, scratch.path))
            val blocker = File(scratch, "blocker").also { it.writeText("x") }
            val second = File(other, "second.zip").also { it.writeBytes(bytes) }
            assertEquals(PickedBackup.Unreadable, BackupIntake.take(second.path, File(blocker, "inside").path))
            assertFalse(second.exists())
            val huge = File(other, "huge.zip").also { it.writeBytes(bytes) }
            assertEquals(PickedBackup.TooLarge, BackupIntake.take(huge.path, scratch.path, limit = bytes.size - 1L))
            assertFalse(huge.exists())
        } finally {
            other.deleteRecursively()
        }
    }
}
