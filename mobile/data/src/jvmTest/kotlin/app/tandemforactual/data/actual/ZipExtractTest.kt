package app.tandemforactual.data.actual

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.Sink
import kotlinx.io.buffered
import kotlinx.io.readByteArray

class ZipExtractTest {
    private val files = mutableListOf<File>()

    private fun zipFile(
        entries: Map<String, ByteArray>,
        method: Int = ZipEntry.DEFLATED,
    ): File {
        val file = File.createTempFile("extract", ".zip").also(files::add)
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, data) ->
                val entry = ZipEntry(name).apply { this.method = method }
                if (method == ZipEntry.STORED) {
                    entry.size = data.size.toLong()
                    entry.crc = CRC32().apply { update(data) }.value
                }
                zip.putNextEntry(entry)
                zip.write(data)
                zip.closeEntry()
            }
        }
        return file
    }

    private fun unpack(
        file: File,
        wanted: Set<String> = setOf("db.sqlite", "metadata.json"),
        maxTotalBytes: Long = ZipArchive.MAX_FILE_UNPACKED_BYTES,
        checkpoint: () -> Unit = {},
    ): Map<String, ByteArray> {
        val out = LinkedHashMap<String, Buffer>()
        ZipArchive.extract(file.path, maxTotalBytes, checkpoint) { name -> if (name in wanted) Buffer().also { out[name] = it } else null }
        return out.mapValues { it.value.readByteArray() }
    }

    private fun ByteArray.putU32(
        offset: Int,
        value: Long,
    ) = repeat(4) { this[offset + it] = (value shr (8 * it)).toByte() }

    private fun centralDirectory(zip: ByteArray): Int {
        val end = (zip.size - 22 downTo 0).first { zip[it] == 0x50.toByte() && zip[it + 1] == 0x4b.toByte() && zip[it + 2] == 5.toByte() }
        return (0 until 4).sumOf { (zip[end + 16 + it].toInt() and 0xff) shl (8 * it) }
    }

    @Test
    fun streamsTheWantedEntriesAndSkipsTheOthers() {
        val database = Random(1).nextBytes(400_000) + ByteArray(200_000) + "tail".encodeToByteArray()
        val metadata = """{"id":"x"}""".encodeToByteArray()
        val entries =
            mapOf(
                "other/" to ByteArray(0),
                "junk.bin" to Random(2).nextBytes(9_000),
                "db.sqlite" to database,
                "metadata.json" to metadata,
            )
        for (method in listOf(ZipEntry.DEFLATED, ZipEntry.STORED)) {
            var chunks = 0
            val read = unpack(zipFile(entries, method), checkpoint = { chunks++ })
            assertContentEquals(database, read.getValue("db.sqlite"))
            assertContentEquals(metadata, read.getValue("metadata.json"))
            assertEquals(2, read.size)
            assertTrue(chunks > 2, "method $method wrote in chunks")
        }
    }

    @Test
    fun findsTheCentralDirectoryInTheEndOfALargeFile() {
        val file = zipFile(mapOf("db.sqlite" to Random(3).nextBytes(500_000), "metadata.json" to ByteArray(3)), ZipEntry.STORED)
        assertEquals(3, unpack(file).getValue("metadata.json").size)
    }

    @Test
    fun aFileThatIsMissingOrNotAZipIsRejected() {
        assertFailsWith<ZipFormatException> { unpack(File("/nonexistent/budget.zip")) }
        val text = File.createTempFile("extract", ".txt").also(files::add).apply { writeText("not a zip file at all, just text") }
        assertFailsWith<ZipFormatException> { unpack(text) }
    }

    @Test
    fun aCentralDirectoryLongerThanTheTailIsRejected() {
        val entries = (0 until 3_000).associate { "entry-with-a-rather-long-name-to-fill-the-directory-$it" to ByteArray(0) }
        assertFailsWith<ZipFormatException> { unpack(zipFile(entries)) }
    }

    @Test
    fun entriesPastTheEndOfTheFileAreRejected() {
        val data = Random(4).nextBytes(2_000)
        val bytes = zipFile(mapOf("db.sqlite" to data, "metadata.json" to ByteArray(5)), ZipEntry.STORED).readBytes()
        val second = centralDirectory(bytes).let { first -> first + 46 + "db.sqlite".length }

        fun withOffset(
            central: Int,
            offset: Long,
        ) = File
            .createTempFile(
                "extract",
                ".zip",
            ).also(files::add)
            .apply { writeBytes(bytes.copyOf().also { it.putU32(central + 42, offset) }) }
        assertFailsWith<ZipFormatException>("beyond the file") { unpack(withOffset(second, 10_000_000L)) }
        assertFailsWith<ZipFormatException>("short header") { unpack(withOffset(second, bytes.size - 10L)) }
        assertFailsWith<ZipFormatException>("overlap") { unpack(withOffset(second, 0L)) }
        val longSkip =
            File.createTempFile("extract", ".zip").also(files::add).apply {
                writeBytes(
                    bytes.copyOf().also {
                        it.putU32(second + 20, 0x7fffffffL)
                    },
                )
            }
        assertFailsWith<ZipFormatException>("skipped entry beyond the file") { unpack(longSkip, wanted = setOf("db.sqlite")) }
    }

    @Test
    fun aDamagedEntryFailsItsChecksAndStillClosesItsSink() {
        val data = Random(5).nextBytes(5_000)
        val bytes = zipFile(mapOf("db.sqlite" to data)).readBytes()
        val crc = centralDirectory(bytes) + 16
        val damaged =
            File.createTempFile("extract", ".zip").also(files::add).apply {
                writeBytes(
                    bytes.copyOf().also {
                        it[crc] =
                            (it[crc] + 1).toByte()
                    },
                )
            }
        var closed = false
        val sink =
            object : RawSink {
                override fun write(
                    source: Buffer,
                    byteCount: Long,
                ) = source.skip(byteCount)

                override fun flush() = Unit

                override fun close() {
                    closed = true
                }
            }.buffered()

        assertFailsWith<ZipFormatException> { ZipArchive.extract(damaged.path) { name -> sink.takeIf { name == "db.sqlite" } } }
        assertTrue(closed)
    }

    @Test
    fun anEntryOverTheTotalLimitIsRejectedBeforeAnythingIsWritten() {
        val file = zipFile(mapOf("db.sqlite" to ByteArray(10_000), "metadata.json" to ByteArray(10)))
        var opened = false
        assertFailsWith<ZipFormatException> {
            ZipArchive.extract(file.path, maxTotalBytes = 9_000) {
                opened = true
                null
            }
        }
        assertFalse(opened)
    }

    @Test
    fun aStoredEntryWhoseSizesDisagreeIsRejected() {
        val bytes = zipFile(mapOf("db.sqlite" to ByteArray(100)), ZipEntry.STORED).readBytes()
        val central = centralDirectory(bytes)
        val file =
            File.createTempFile("extract", ".zip").also(files::add).apply {
                writeBytes(bytes.copyOf().also { it.putU32(central + 20, 90L) })
            }
        assertFailsWith<ZipFormatException> { unpack(file) }
    }

    private fun patched(
        bytes: ByteArray,
        change: (ByteArray) -> Unit,
    ): File = File.createTempFile("extract", ".zip").also(files::add).apply { writeBytes(bytes.copyOf().also(change)) }

    @Test
    fun anUnknownCompressionMethodIsRejected() {
        val bytes = zipFile(mapOf("db.sqlite" to ByteArray(100)), ZipEntry.STORED).readBytes()
        val file = patched(bytes) { it[centralDirectory(it) + 10] = 99 }
        val failure = assertFailsWith<ZipFormatException> { unpack(file) }
        assertTrue(failure.message.orEmpty().contains("unsupported compression"))
    }

    @Test
    fun aStoredEntryThatRunsPastTheEndOfTheFileIsRejectedOnDiskAndInMemory() {
        val bytes = zipFile(mapOf("db.sqlite" to ByteArray(100)), ZipEntry.STORED).readBytes()
        val longer =
            patched(bytes) {
                val central = centralDirectory(it)
                it.putU32(central + 20, 4_000L)
                it.putU32(central + 24, 4_000L)
            }
        assertFailsWith<ZipFormatException> { unpack(longer) }
        assertFailsWith<ZipFormatException> { ZipArchive.read(longer.readBytes()) }
    }

    @Test
    fun aLocalHeaderThatIsntOneIsRejected() {
        val bytes = zipFile(mapOf("db.sqlite" to ByteArray(100)), ZipEntry.STORED).readBytes()
        val file = patched(bytes) { it.putU32(centralDirectory(it) + 42, 10L) }
        assertFailsWith<ZipFormatException> { unpack(file) }
    }

    @Test
    fun aZipWithTheLongestCommentIsStillFound() {
        val file = File.createTempFile("extract", ".zip").also(files::add)
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.setComment("c".repeat(0xffff))
            zip.putNextEntry(ZipEntry("db.sqlite"))
            zip.write(ByteArray(10))
            zip.closeEntry()
        }
        assertEquals(10, unpack(file).getValue("db.sqlite").size)
    }

    @Test
    fun twoEntriesWithTheSameNameAreRefused() {
        val bytes = zipFile(mapOf("a.sqlite" to ByteArray(10), "b.sqlite" to ByteArray(10)), ZipEntry.STORED).readBytes()
        val file =
            patched(bytes) {
                val first = centralDirectory(it) + 46
                "a.sqlite".encodeToByteArray().copyInto(it, first + "a.sqlite".length + 46)
            }
        val failure = assertFailsWith<ZipFormatException> { unpack(file, wanted = setOf("a.sqlite")) }
        assertTrue(failure.message.orEmpty().contains("duplicate"))
    }

    @AfterTest
    fun cleanUp() {
        files.forEach(File::delete)
    }
}
