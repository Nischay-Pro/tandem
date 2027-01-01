package app.tandemforactual.data.actual

import kotlinx.io.Buffer
import kotlinx.io.Sink
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

open class ZipFormatException(
    message: String,
) : IllegalArgumentException(message)

/** The zip holds more than the limit it's read with allows. */
class ZipTooLargeException(
    message: String,
) : ZipFormatException(message)

internal fun zipCheck(
    valid: Boolean,
    problem: String,
) {
    if (!valid) throw ZipFormatException(problem)
}

/** Reads the stored and deflated entries of a zip file, such as the budget files Actual's server returns. */
object ZipArchive {
    /** The most a zip unpacked in memory may hold, such as a backup being restored. */
    const val MAX_UNPACKED_BYTES = 1L shl 28

    /** The most a zip unpacked from a file may hold; the unpacking never keeps more than a small window. */
    const val MAX_FILE_UNPACKED_BYTES = 1L shl 30

    internal const val LOCAL_SIGNATURE = 0x04034b50L
    internal const val CENTRAL_SIGNATURE = 0x02014b50L
    private const val END_SIGNATURE = 0x06054b50L

    internal const val STORED = 0

    private const val ZIP_VERSION_2_0 = 20
    private const val UTF8_NAMES = 0x0800
    private const val DOS_DATE_1980_01_01 = 0x21
    private const val LOCAL_BYTES = 30
    private const val CENTRAL_BYTES = 46
    private const val END_BYTES = 22
    private const val CENTRAL_START_BYTES = 256
    private const val TAIL_BYTES = 1L shl 17

    internal const val BYTE_MASK = 0xff
    internal const val BITS_PER_BYTE = 8
    internal const val U32_BYTES = 4
    internal const val CRC_ALL_ONES = 0xFFFFFFFFL
    private const val CRC_POLYNOMIAL = 0xEDB88320L

    fun read(
        bytes: ByteArray,
        maxTotalBytes: Long = MAX_UNPACKED_BYTES,
    ): Map<String, ByteArray> {
        val entries = LinkedHashMap<String, Buffer>()
        ZipUnpacker.unpack(bytes, 0L, maxTotalBytes, {}, { false }, { ZipUnpacker.BytesSource(bytes).buffered() }) { name ->
            Buffer().also { entries[name] = it }
        }
        return entries.mapValues { it.value.readByteArray() }
    }

    /**
     * Unpacks the zip file at [path] one entry at a time, writing each entry to the sink [open] returns for its name
     * (an entry whose name gets null is skipped). Only the end of the file and a 32 KB window are held in memory;
     * [checkpoint] runs after every chunk written. The sinks are closed, also on failure.
     */
    fun extract(
        path: String,
        maxTotalBytes: Long = MAX_FILE_UNPACKED_BYTES,
        checkpoint: () -> Unit = {},
        tailBytes: Long = TAIL_BYTES,
        damaged: (name: String) -> Boolean = { false },
        open: (name: String) -> Sink?,
    ) {
        val file = Path(path)
        val size = SystemFileSystem.metadataOrNull(file)?.size ?: throw ZipFormatException("not a zip file")
        val tailStart = maxOf(0L, size - tailBytes)
        val tail =
            SystemFileSystem.source(file).buffered().use {
                it.skip(tailStart)
                it.readByteArray()
            }
        ZipUnpacker.unpack(tail, tailStart, maxTotalBytes, checkpoint, damaged, { SystemFileSystem.source(file).buffered() }, open)
    }

    /** A zip of [entries] stored without compression, which every unzip tool and Actual's import can read. */
    fun write(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteSink(entries.entries.sumOf { storedSize(it.key, it.value.size) } + END_BYTES)
        val zip = Writer(out::bytes)
        entries.forEach { (name, data) -> zip.entry(name, data) }
        zip.finish()
        return out.toByteArray()
    }

    /** The most a stored entry of [size] bytes adds to a zip, its headers included. */
    fun storedSize(
        name: String,
        size: Int,
    ): Int = LOCAL_BYTES + CENTRAL_BYTES + 2 * name.encodeToByteArray().size + size

    /** Writes a zip of stored entries to [out] one at a time, so no more than one entry need be in memory. */
    class Writer(
        private val out: (ByteArray) -> Unit,
    ) {
        private val central = ByteSink(CENTRAL_START_BYTES)
        private var offset = 0L
        private var count = 0

        fun entry(
            name: String,
            data: ByteArray,
        ) {
            val nameBytes = name.encodeToByteArray()
            val crc = crc32(data)
            val local = ByteSink(LOCAL_BYTES + nameBytes.size)
            local.header(LOCAL_SIGNATURE, crc, data.size, nameBytes.size, central = false)
            local.bytes(nameBytes)
            central.header(CENTRAL_SIGNATURE, crc, data.size, nameBytes.size, central = true)
            central.u32(offset)
            central.bytes(nameBytes)
            out(local.toByteArray())
            out(data)
            offset += local.size + data.size
            count++
        }

        fun finish() {
            val end = ByteSink(END_BYTES)
            end.u32(END_SIGNATURE)
            end.u16(0)
            end.u16(0)
            end.u16(count)
            end.u16(count)
            end.u32(central.size.toLong())
            end.u32(offset)
            end.u16(0)
            out(central.toByteArray())
            out(end.toByteArray())
        }
    }

    /** A byte array that grows as it is written to. */
    class ByteSink(
        capacity: Int,
    ) {
        private var buffer = ByteArray(capacity)
        var size = 0
            private set

        fun bytes(data: ByteArray) {
            if (size + data.size > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, size + data.size))
            data.copyInto(buffer, size)
            size += data.size
        }

        fun u16(value: Int) = bytes(byteArrayOf(value.toByte(), (value shr BITS_PER_BYTE).toByte()))

        fun u32(value: Long) = bytes(ByteArray(U32_BYTES) { (value shr (BITS_PER_BYTE * it)).toByte() })

        /** A local or central file header up to the name, stored, UTF-8 names, dated 1980-01-01. */
        fun header(
            signature: Long,
            crc: Long,
            length: Int,
            nameLength: Int,
            central: Boolean,
        ) {
            u32(signature)
            if (central) u16(ZIP_VERSION_2_0)
            u16(ZIP_VERSION_2_0)
            u16(UTF8_NAMES)
            u16(STORED)
            u16(0)
            u16(DOS_DATE_1980_01_01)
            u32(crc)
            u32(length.toLong())
            u32(length.toLong())
            u16(nameLength)
            u16(0)
            if (central) {
                u16(0)
                u16(0)
                u16(0)
                u32(0)
            }
        }

        /** The bytes written, without a copy when they fill the array exactly. */
        fun toByteArray(): ByteArray = if (size == buffer.size) buffer else buffer.copyOf(size)
    }

    private val crcTable =
        LongArray(256) { n ->
            var c = n.toLong()
            repeat(BITS_PER_BYTE) { c = if (c and 1L != 0L) CRC_POLYNOMIAL xor (c ushr 1) else c ushr 1 }
            c
        }

    internal fun crc32(data: ByteArray): Long = crcUpdate(CRC_ALL_ONES, data, 0, data.size) xor CRC_ALL_ONES

    internal fun crcUpdate(
        crc: Long,
        data: ByteArray,
        from: Int,
        length: Int,
    ): Long {
        var c = crc
        for (i in from until from + length) {
            c =
                crcTable[((c xor data[i].toLong()) and BYTE_MASK.toLong()).toInt()] xor (c ushr BITS_PER_BYTE)
        }
        return c
    }
}
