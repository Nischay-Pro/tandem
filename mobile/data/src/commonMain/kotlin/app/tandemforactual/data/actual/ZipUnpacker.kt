package app.tandemforactual.data.actual

import app.tandemforactual.data.actual.ZipArchive.BITS_PER_BYTE
import app.tandemforactual.data.actual.ZipArchive.BYTE_MASK
import app.tandemforactual.data.actual.ZipArchive.CENTRAL_SIGNATURE
import app.tandemforactual.data.actual.ZipArchive.CRC_ALL_ONES
import app.tandemforactual.data.actual.ZipArchive.LOCAL_SIGNATURE
import app.tandemforactual.data.actual.ZipArchive.STORED
import app.tandemforactual.data.actual.ZipArchive.U32_BYTES
import kotlinx.io.Buffer
import kotlinx.io.EOFException
import kotlinx.io.RawSource
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.readByteArray

/** Reads a zip's central directory from its tail, then streams the entries one by one in file order. */
internal object ZipUnpacker {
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

    private const val DEFLATED = 8
    private const val COPY_CHUNK_BYTES = 1 shl 16

    private const val U16_BITS = 16
    private const val U16_BYTES = 2

    private class CentralEntry(
        bytes: ByteArray,
        offset: Int,
    ) {
        val method = u16(bytes, offset + CENTRAL_METHOD)
        val crc = u32(bytes, offset + CENTRAL_CRC)
        val compressedSize = u32(bytes, offset + CENTRAL_COMPRESSED_SIZE)
        val size = u32(bytes, offset + CENTRAL_SIZE)
        private val nameLength = u16(bytes, offset + CENTRAL_NAME_LENGTH)
        val localOffset = u32(bytes, offset + CENTRAL_LOCAL_OFFSET)
        val name = nameAt(bytes, offset + CENTRAL_HEADER_SIZE, nameLength)
        val next =
            offset + CENTRAL_HEADER_SIZE + nameLength + u16(bytes, offset + CENTRAL_EXTRA_LENGTH) +
                u16(bytes, offset + CENTRAL_COMMENT_LENGTH)
    }

    /** A [RawSource] over [bytes], so an archive already in memory takes the same path as one on disk. */
    class BytesSource(
        private val bytes: ByteArray,
    ) : RawSource {
        private var position = 0

        override fun readAtMostTo(
            sink: Buffer,
            byteCount: Long,
        ): Long {
            if (position == bytes.size) return -1
            val length = minOf(byteCount, (bytes.size - position).toLong()).toInt()
            sink.write(bytes, position, position + length)
            position += length
            return length.toLong()
        }

        override fun close() = Unit
    }

    /**
     * Unpacks the archive whose last bytes are [tail], which starts at [tailStart] in the archive, reading the entries
     * from [reopen]'s source. Every entry whose name [open] gives a sink goes there; the others are skipped.
     */
    fun unpack(
        tail: ByteArray,
        tailStart: Long,
        maxTotalBytes: Long,
        checkpoint: () -> Unit,
        damaged: (String) -> Boolean,
        reopen: () -> Source,
        open: (String) -> Sink?,
    ) {
        val end = findEndOfCentralDirectory(tail)
        val count = u16(tail, end + END_ENTRY_COUNT)
        val centralStart = u32(tail, end + END_CENTRAL_OFFSET) - tailStart
        zipCheck(centralStart in 0..tail.size, "central directory too large")
        var offset = centralStart.toInt()
        var remaining = maxTotalBytes
        val names = HashSet<String>()
        val entries =
            List(count) {
                zipCheck(u32(tail, offset) == CENTRAL_SIGNATURE, "bad central directory")
                CentralEntry(tail, offset).also { entry ->
                    offset = entry.next
                    zipCheck(names.add(entry.name), "duplicate entry")
                    if (entry.size > remaining) throw ZipTooLargeException("archive too large")
                    remaining -= entry.size
                }
            }
        reopen().use { source ->
            var position = 0L
            for (entry in entries.sortedBy { it.localOffset }) {
                zipCheck(entry.localOffset >= position, "overlapping entries")
                position = enterEntry(source, entry, position) + entry.compressedSize
                val sink = if (entry.name.endsWith("/")) null else open(entry.name)
                try {
                    if (sink == null) skipBytes(source, entry.compressedSize) else copyEntry(source, entry, sink, checkpoint, damaged)
                } finally {
                    sink?.close()
                }
            }
        }
    }

    private fun enterEntry(
        source: Source,
        entry: CentralEntry,
        position: Long,
    ): Long {
        skipBytes(source, entry.localOffset - position)
        zipCheck(source.request(LOCAL_HEADER_SIZE.toLong()), "truncated entry")
        val header = source.readByteArray(LOCAL_HEADER_SIZE)
        zipCheck(u32(header, 0) == LOCAL_SIGNATURE, "bad local header")
        val nameAndExtra = u16(header, LOCAL_NAME_LENGTH) + u16(header, LOCAL_EXTRA_LENGTH)
        skipBytes(source, nameAndExtra.toLong())
        return entry.localOffset + LOCAL_HEADER_SIZE + nameAndExtra
    }

    private fun skipBytes(
        source: Source,
        count: Long,
    ) {
        try {
            source.skip(count)
        } catch (_: EOFException) {
            throw ZipFormatException("truncated entry")
        }
    }

    private fun copyEntry(
        source: Source,
        entry: CentralEntry,
        sink: Sink,
        checkpoint: () -> Unit,
        damaged: (String) -> Boolean,
    ) {
        var crc = CRC_ALL_ONES
        var written = 0L
        val emit = { chunk: ByteArray, from: Int, length: Int ->
            sink.write(chunk, from, from + length)
            crc = ZipArchive.crcUpdate(crc, chunk, from, length)
            written += length
            checkpoint()
        }
        when (entry.method) {
            STORED -> {
                zipCheck(entry.compressedSize == entry.size, "size mismatch")
                copyStored(source, entry.size, emit)
            }

            DEFLATED -> {
                skipBytes(source, Inflater.inflate(source, entry.compressedSize, entry.size, emit))
            }

            else -> {
                throw ZipFormatException("unsupported compression ${entry.method}")
            }
        }
        zipCheck(written == entry.size, "size mismatch")
        // The entry has been read whole, so the next one can still be, if the caller does without this one.
        zipCheck((crc xor CRC_ALL_ONES) == entry.crc || damaged(entry.name), "crc mismatch")
        sink.flush()
    }

    private fun copyStored(
        source: Source,
        size: Long,
        emit: (ByteArray, Int, Int) -> Unit,
    ) {
        val chunk = ByteArray(COPY_CHUNK_BYTES)
        var left = size
        while (left > 0) {
            val read = source.readAtMostTo(chunk, 0, minOf(left, chunk.size.toLong()).toInt())
            zipCheck(read > 0, "truncated entry")
            emit(chunk, 0, read)
            left -= read
        }
    }

    private fun findEndOfCentralDirectory(bytes: ByteArray): Int {
        val last = bytes.size - END_RECORD_SIZE
        val first = maxOf(0, last - MAX_COMMENT_LENGTH)
        return (last downTo first).firstOrNull { u32(bytes, it) == END_SIGNATURE } ?: throw ZipFormatException("not a zip file")
    }

    private fun nameAt(
        b: ByteArray,
        start: Int,
        length: Int,
    ): String {
        zipCheck(start + length <= b.size, "truncated entry")
        return b.decodeToString(start, start + length)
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
