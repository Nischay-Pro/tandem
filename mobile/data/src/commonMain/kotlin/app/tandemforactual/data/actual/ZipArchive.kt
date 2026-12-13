package app.tandemforactual.data.actual

class ZipFormatException(
    message: String,
) : IllegalArgumentException(message)

internal fun zipCheck(
    valid: Boolean,
    problem: String,
) {
    if (!valid) throw ZipFormatException(problem)
}

/** Reads the stored and deflated entries of a zip file, such as the budget files Actual's server returns. */
object ZipArchive {
    /** The most a budget download or backup may unpack to; real budgets are tens of megabytes. */
    const val MAX_UNPACKED_BYTES = 256L shl 20

    private const val LOCAL_SIGNATURE = 0x04034b50L
    private const val CENTRAL_SIGNATURE = 0x02014b50L
    private const val END_SIGNATURE = 0x06054b50L

    private const val END_RECORD_SIZE = 22
    private const val END_ENTRY_COUNT = 10
    private const val END_CENTRAL_OFFSET = 16
    private const val MAX_COMMENT_LENGTH = 0xffff

    private const val CENTRAL_HEADER_SIZE = 46
    private const val CENTRAL_METHOD = 10
    private const val CENTRAL_CRC = 16
    private const val CENTRAL_COMPRESSED_SIZE = 20
    private const val CENTRAL_SIZE = 24
    private const val CENTRAL_NAME_LENGTH = 28
    private const val CENTRAL_EXTRA_LENGTH = 30
    private const val CENTRAL_COMMENT_LENGTH = 32
    private const val CENTRAL_LOCAL_OFFSET = 42

    private const val LOCAL_HEADER_SIZE = 30
    private const val LOCAL_NAME_LENGTH = 26
    private const val LOCAL_EXTRA_LENGTH = 28

    private const val STORED = 0
    private const val DEFLATED = 8

    private const val ZIP_VERSION_2_0 = 20
    private const val UTF8_NAMES = 0x0800
    private const val DOS_DATE_1980_01_01 = 0x21
    private const val WRITE_SLACK_BYTES = 1024
    private const val CENTRAL_START_BYTES = 256

    private const val BYTE_MASK = 0xff
    private const val BITS_PER_BYTE = 8
    private const val U16_BITS = 16
    private const val U16_BYTES = 2
    private const val U32_BYTES = 4
    private const val CRC_ALL_ONES = 0xFFFFFFFFL
    private const val CRC_POLYNOMIAL = 0xEDB88320L

    private class CentralEntry(
        bytes: ByteArray,
        offset: Int,
    ) {
        val method = u16(bytes, offset + CENTRAL_METHOD)
        val crc = u32(bytes, offset + CENTRAL_CRC)
        val compressedSize = u32(bytes, offset + CENTRAL_COMPRESSED_SIZE)
        val size = u32(bytes, offset + CENTRAL_SIZE)
        private val nameLength = u16(bytes, offset + CENTRAL_NAME_LENGTH)
        val localOffset = u32(bytes, offset + CENTRAL_LOCAL_OFFSET).toInt()
        val name = slice(bytes, offset + CENTRAL_HEADER_SIZE.toLong(), nameLength.toLong()).decodeToString()
        val next =
            offset + CENTRAL_HEADER_SIZE + nameLength + u16(bytes, offset + CENTRAL_EXTRA_LENGTH) +
                u16(bytes, offset + CENTRAL_COMMENT_LENGTH)
    }

    fun read(
        bytes: ByteArray,
        maxTotalBytes: Long = MAX_UNPACKED_BYTES,
    ): Map<String, ByteArray> {
        val end = findEndOfCentralDirectory(bytes)
        val count = u16(bytes, end + END_ENTRY_COUNT)
        var offset = u32(bytes, end + END_CENTRAL_OFFSET).toInt()
        var remaining = minOf(maxTotalBytes, Int.MAX_VALUE.toLong())
        val entries = LinkedHashMap<String, ByteArray>()
        repeat(count) {
            zipCheck(u32(bytes, offset) == CENTRAL_SIGNATURE, "bad central directory")
            val entry = CentralEntry(bytes, offset)
            offset = entry.next
            zipCheck(entry.size <= remaining, "archive too large")
            remaining -= entry.size
            val content = entryContent(bytes, entry)
            zipCheck(content.size.toLong() == entry.size, "size mismatch")
            zipCheck(crc32(content) == entry.crc, "crc mismatch")
            if (!entry.name.endsWith("/")) entries[entry.name] = content
        }
        return entries
    }

    private fun entryContent(
        bytes: ByteArray,
        entry: CentralEntry,
    ): ByteArray {
        val localOffset = entry.localOffset
        zipCheck(u32(bytes, localOffset) == LOCAL_SIGNATURE, "bad local header")
        val dataStart =
            localOffset + LOCAL_HEADER_SIZE.toLong() + u16(bytes, localOffset + LOCAL_NAME_LENGTH) +
                u16(bytes, localOffset + LOCAL_EXTRA_LENGTH)
        val data = slice(bytes, dataStart, entry.compressedSize)
        return when (entry.method) {
            STORED -> data
            DEFLATED -> Inflater.inflate(data, entry.size.toInt())
            else -> throw ZipFormatException("unsupported compression ${entry.method}")
        }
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

    internal fun crc32(data: ByteArray): Long {
        var c = CRC_ALL_ONES
        for (b in data) c = crcTable[((c xor b.toLong()) and BYTE_MASK.toLong()).toInt()] xor (c ushr BITS_PER_BYTE)
        return c xor CRC_ALL_ONES
    }

    private fun findEndOfCentralDirectory(bytes: ByteArray): Int {
        val last = bytes.size - END_RECORD_SIZE
        val first = maxOf(0, last - MAX_COMMENT_LENGTH)
        return (last downTo first).firstOrNull { u32(bytes, it) == END_SIGNATURE } ?: throw ZipFormatException("not a zip file")
    }

    private fun slice(
        b: ByteArray,
        start: Long,
        length: Long,
    ): ByteArray {
        zipCheck(start + length <= b.size, "truncated entry")
        return b.copyOfRange(start.toInt(), (start + length).toInt())
    }

    private fun u16(
        b: ByteArray,
        o: Int,
    ): Int {
        zipCheck(o >= 0 && o + U16_BYTES <= b.size, "truncated zip")
        return (b[o].toInt() and BYTE_MASK) or ((b[o + 1].toInt() and BYTE_MASK) shl BITS_PER_BYTE)
    }

    private fun u32(
        b: ByteArray,
        o: Int,
    ): Long {
        zipCheck(o >= 0 && o + U32_BYTES <= b.size, "truncated zip")
        return (u16(b, o).toLong()) or (u16(b, o + U16_BYTES).toLong() shl U16_BITS)
    }
}
