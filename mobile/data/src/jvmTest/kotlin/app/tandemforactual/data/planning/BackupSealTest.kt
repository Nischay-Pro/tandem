package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ZipArchive
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.io.Buffer
import kotlinx.io.readByteArray

/** The sealed format of a backup: nothing cut off, moved, repeated or changed is opened. */
class BackupSealTest {
    private val directory = Files.createTempDirectory("sealed-backup").toFile()

    @AfterTest
    fun cleanUp() {
        directory.deleteRecursively()
    }

    private val plain = Random(5).nextBytes(BackupSeal.CHUNK_BYTES * 2 + 100)
    private val sealed = seal(plain)
    private val header = sealed.copyOfRange(0, HEADER)
    private val chunks = chunksOf(sealed)

    private fun seal(bytes: ByteArray): ByteArray {
        val out = ZipArchive.ByteSink(BackupSeal.sealedSize(bytes.size))
        BackupSeal.Writer(PASSPHRASE, out::bytes).apply {
            write(bytes)
            finish()
        }
        return out.toByteArray()
    }

    private fun chunksOf(file: ByteArray): List<ByteArray> {
        var at = HEADER
        return buildList {
            while (at < file.size) {
                val length = (1..4).fold(0) { total, i -> total * 256 + (file[at + i].toInt() and 255) }
                add(file.copyOfRange(at, at + CHUNK_HEADER + length))
                at += CHUNK_HEADER + length
            }
        }
    }

    private fun open(
        file: ByteArray,
        passphrase: String = PASSPHRASE,
    ): Pair<Unsealed, ByteArray> {
        val source = Buffer().apply { write(file) }
        val sink = Buffer()
        return BackupSeal.open(source, passphrase, sink) to sink.readByteArray()
    }

    private fun joined(vararg parts: ByteArray) = parts.fold(header) { all, part -> all + part }

    @Test
    fun opensWhatItSealedInChunksWithFreshNonces() {
        assertEquals(3, chunks.size)
        assertEquals(listOf<Byte>(0, 0, 1), chunks.map { it[0] })
        assertEquals(3, chunks.map { it.copyOfRange(CHUNK_HEADER - 12, CHUNK_HEADER).toList() }.toSet().size)
        assertTrue(sealed.size <= BackupSeal.sealedSize(plain.size))
        listOf(plain, ByteArray(0), ByteArray(BackupSeal.CHUNK_BYTES)).forEach { bytes ->
            val (result, opened) = open(seal(bytes))
            assertEquals(Unsealed.DONE, result)
            assertContentEquals(bytes, opened)
        }
    }

    @Test
    fun refusesChunksThatAreCutOffMovedOrRepeated() {
        val (first, second, last) = chunks
        listOf(
            joined(first, second),
            joined(second, first, last),
            joined(first, first, second, last),
            joined(first, second, last, last),
            joined(first, last),
            sealed.copyOf(sealed.size - 1),
            header,
            sealed + byteArrayOf(0),
            joined(first, second.copyOf().also { it[0] = 1 }),
            joined(first, second.copyOf().also { it[0] = 7 }, last),
            joined(first, second.copyOf().also { it[1] = 127 }, last),
            joined(first, second, last.copyOf().also { it[it.lastIndex]++ }),
        ).forEach { assertTrue(open(it).first != Unsealed.DONE) }
    }

    @Test
    fun saysWhetherThePassphraseOrTheFileIsWrong() {
        assertEquals(Unsealed.WRONG_PASSPHRASE, open(sealed, "wrong horse").first)
        assertEquals(Unsealed.DAMAGED, open(sealed.copyOf().also { it[BackupSeal.MAGIC.size] = 127 }).first)
        assertEquals(Unsealed.DAMAGED, open(sealed.copyOf(10)).first)
    }

    @Test
    fun theHeaderIsPartOfWhatIsAuthenticated() {
        // One iteration more is still accepted, and gives another key and other authenticated data.
        val changed = sealed.copyOf().also { it[BackupSeal.MAGIC.size + 3]++ }
        assertEquals(Unsealed.WRONG_PASSPHRASE, open(changed).first)
    }

    @Test
    fun aPlanningFileOfALaterVersionSaysSo() {
        val text = """{"format":"tandem-planning-backup","version":2,"records":[]}"""
        val database = "SQLite format 3\u0000".encodeToByteArray()
        val zipped = ZipArchive.write(mapOf("db.sqlite" to database, "tandem-planning.json" to text.encodeToByteArray()))
        listOf(text.encodeToByteArray(), zipped).forEach { bytes ->
            val file = File(directory, "newer-${bytes.size}").also { it.writeBytes(bytes) }
            assertEquals(
                OpenedBackup.Rejected(BackupFileProblem.NEWER_VERSION),
                BackupArchive.openFile(file.path, null, directory.path),
            )
        }
    }

    @Test
    fun aFileFromALaterVersionSaysSo() {
        val later = sealed.copyOf().also { it[BackupSeal.MAGIC.size - 1] = '3'.code.toByte() }
        val file = File(directory, "later").also { it.writeBytes(later) }
        assertEquals(
            OpenedBackup.Rejected(BackupFileProblem.NEWER_VERSION),
            BackupArchive.openFile(file.path, PASSPHRASE, directory.path),
        )
    }

    private companion object {
        const val PASSPHRASE = "correct horse"
        const val HEADER = 28
        const val CHUNK_HEADER = 17
    }
}
