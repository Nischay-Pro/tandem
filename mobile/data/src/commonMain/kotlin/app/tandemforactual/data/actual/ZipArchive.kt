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
    private const val WRITE_SLACK_BYTES = 1024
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
        ZipUnpacker.unpack(bytes, 0L, maxTotalBytes, {}, { ZipUnpacker.BytesSource(bytes).buffered() }) { name ->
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
        open: (name: String) -> Sink?,
    ) {
        val file = Path(path)
        val size = SystemFileSystem.metadataOrNull(file)?.size ?: throw ZipFormatException("not a zip file")
        val tailStart = maxOf(0L, size - TAIL_BYTES)
        val tail =
            SystemFileSystem.source(file).buffered().use {
                it.skip(tailStart)
                it.readByteArray()
            }
        ZipUnpacker.unpack(tail, tailStart, maxTotalBytes, checkpoint, { SystemFileSystem.source(file).buffered() }, open)
    }

    /** A zip of [entries] stored without compression, which every unzip tool and Actual's import can read. */
    fun write(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteSink(entries.values.sumOf { it.size } + WRITE_SLACK_BYTES)
        val central = ByteSink(CENTRAL_START_BYTES)
        for ((name, data) in entries) {
            val nameBytes = name.encodeToByteArray()
            val crc = crc32(data)
            val offset = out.size.toLong()
            out.header(LOCAL_SIGNATURE, crc, data.size, nameBytes.size, central = false)
            out.bytes(nameBytes)
            out.bytes(data)
            central.header(CENTRAL_SIGNATURE, crc, data.size, nameBytes.size, central = true)
            central.u32(offset)
            central.bytes(nameBytes)
        }
        val centralStart = out.size.toLong()
        out.bytes(central.toByteArray())
        out.u32(END_SIGNATURE)
        out.u16(0)
        out.u16(0)
        out.u16(entries.size)
        out.u16(entries.size)
        out.u32(central.size.toLong())
        out.u32(centralStart)
        out.u16(0)
        return out.toByteArray()
    }

    private class ByteSink(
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

        fun toByteArray(): ByteArray = buffer.copyOf(size)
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
