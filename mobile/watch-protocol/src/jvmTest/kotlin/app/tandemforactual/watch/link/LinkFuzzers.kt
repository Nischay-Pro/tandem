package app.tandemforactual.watch.link

import kotlinx.coroutines.runBlocking

/** Reads a nearby device's bytes as frames, in reads as short as the first byte asks for. */
object LinkFrameFuzzer {
    @JvmStatic
    fun fuzzerTestOneInput(data: ByteArray) {
        if (data.isEmpty()) return
        val reader = FrameReader(ChunkedInput(data.copyOfRange(1, data.size), (data[0].toInt() and BYTE_MASK) + 1))
        runBlocking {
            var frame = nextFrame(reader)
            while (frame != null) {
                check(frame.size in 1..MAX_FRAME_BYTES) { "A frame of ${frame.size} bytes was read" }
                check(nextFrame(FrameReader(ChunkedInput(framed(frame), frame.size))).contentEquals(frame)) {
                    "A frame changed when written and read again"
                }
                frame = nextFrame(reader)
            }
        }
    }
}

/** Decodes a frame's bytes as an envelope, and checks that a decoded message encodes to bytes that decode the same way. */
object LinkEnvelopeFuzzer {
    @JvmStatic
    fun fuzzerTestOneInput(data: ByteArray) {
        val envelope = decodedOrNull(data) ?: return
        val message = envelope.message ?: return
        val encoded = encodeEnvelope(envelope.id, message)
        val again = checkNotNull(decodedOrNull(encoded)) { "An encoded envelope was malformed" }
        check(again.id == envelope.id) { "The id changed from ${envelope.id} to ${again.id}" }
        val reencoded = encodeEnvelope(again.id, checkNotNull(again.message) { "An encoded message wasn't known" })
        check(reencoded.contentEquals(encoded)) { "An envelope changed when decoded and encoded again" }
    }
}

private class ChunkedInput(
    private val bytes: ByteArray,
    private val chunk: Int,
) : LinkInput {
    private var at = 0

    override suspend fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (at == bytes.size) return -1
        val count = minOf(length, chunk, bytes.size - at)
        bytes.copyInto(buffer, offset, at, at + count)
        at += count
        return count
    }
}

private suspend fun nextFrame(reader: FrameReader): ByteArray? =
    try {
        reader.read()
    } catch (e: LinkException) {
        check(e.failure == LinkFailure.CLOSED || e.failure == LinkFailure.MALFORMED) { "Reading failed with ${e.failure}" }
        null
    }

private suspend fun framed(payload: ByteArray): ByteArray {
    var written = ByteArray(0)
    val output =
        object : LinkOutput {
            override suspend fun write(bytes: ByteArray) {
                written += bytes
            }
        }
    output.writeFrame(payload)
    return written
}

private fun decodedOrNull(bytes: ByteArray): Envelope? =
    try {
        decodeEnvelope(bytes)
    } catch (e: LinkException) {
        check(e.failure == LinkFailure.MALFORMED) { "Decoding failed with ${e.failure}" }
        null
    }
