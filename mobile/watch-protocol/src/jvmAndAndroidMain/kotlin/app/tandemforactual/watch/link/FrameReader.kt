package app.tandemforactual.watch.link

/** Reads frames: a 2-byte big-endian length, then that many bytes. */
internal class FrameReader(
    private val input: LinkInput,
) {
    private val header = ByteArray(FRAME_LENGTH_BYTES)

    suspend fun read(): ByteArray {
        val got = readFully(header)
        if (got == 0) linkFailure(LinkFailure.CLOSED)
        if (got < header.size) linkFailure(LinkFailure.MALFORMED)
        val length = ((header[0].toInt() and BYTE_MASK) shl Byte.SIZE_BITS) or (header[1].toInt() and BYTE_MASK)
        if (length == 0 || length > MAX_FRAME_BYTES) linkFailure(LinkFailure.MALFORMED)
        val payload = ByteArray(length)
        if (readFully(payload) < length) linkFailure(LinkFailure.MALFORMED)
        return payload
    }

    private suspend fun readFully(buffer: ByteArray): Int {
        var filled = 0
        while (filled < buffer.size) {
            val count = input.read(buffer, filled, buffer.size - filled)
            if (count < 0) break
            filled += count
        }
        return filled
    }
}

internal suspend fun LinkOutput.writeFrame(payload: ByteArray) {
    if (payload.isEmpty() || payload.size > MAX_FRAME_BYTES) linkFailure(LinkFailure.MALFORMED)
    write(byteArrayOf((payload.size shr Byte.SIZE_BITS).toByte(), payload.size.toByte()) + payload)
}
