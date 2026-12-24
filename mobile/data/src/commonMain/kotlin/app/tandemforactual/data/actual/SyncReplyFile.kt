package app.tandemforactual.data.actual

import kotlinx.io.EOFException
import kotlinx.io.Source
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/**
 * Reads a sync reply stored in the file at [path]: the merkle is read now, the messages one at a time as they are
 * asked for, so the reply is never held whole. [SyncResponse.release] deletes the file.
 */
fun SyncProtocol.decodeResponseFile(
    path: String,
    maxMessageBytes: Int = MAX_MESSAGE_BYTES,
): SyncResponse {
    val reply = ReplyFile(Path(path), maxMessageBytes)
    var merkle = ""
    for ((_, content) in reply.fields { it == SyncProtocol.RESPONSE_MERKLE }) merkle = content.decodeToString()
    return SyncResponse(
        messages = UnreadMessages,
        merkle = merkle,
        envelopes =
            Iterable {
                iterator {
                    for ((_, content) in reply.fields { it == SyncProtocol.RESPONSE_MESSAGES }) yield(SyncProtocol.decodeEnvelope(content))
                }
            },
        release = { SystemFileSystem.delete(reply.file, mustExist = false) },
    )
}

private class ReplyFile(
    val file: Path,
    private val maxMessageBytes: Int,
) {
    /** The length-delimited fields of the reply that [wanted] accepts, one at a time; the others are skipped unread. */
    fun fields(wanted: (Int) -> Boolean): Iterator<Pair<Int, ByteArray>> =
        iterator {
            val size = SystemFileSystem.metadataOrNull(file)?.size ?: throw ProtocolException("reply missing")
            val position = Position()
            try {
                SystemFileSystem.source(file).buffered().use { source ->
                    while (!source.exhausted()) {
                        val tag = source.varint(position)
                        val field = (tag ushr TAG_TYPE_BITS).toInt()
                        when ((tag and WIRE_TYPE_MASK).toInt()) {
                            WIRE_VARINT -> {
                                source.varint(position)
                            }

                            WIRE_FIXED_64 -> {
                                source.skipFixed(Long.SIZE_BYTES, position)
                            }

                            WIRE_FIXED_32 -> {
                                source.skipFixed(Int.SIZE_BYTES, position)
                            }

                            WIRE_LENGTH_DELIMITED -> {
                                val length = source.varint(position)
                                if (length < 0 || length > size - position.value) throw ProtocolException("field length out of range")
                                position.value += length
                                if (!wanted(field)) {
                                    source.skip(length)
                                } else {
                                    if (length > maxMessageBytes) throw ActualSyncException("invalid-sync-reply")
                                    yield(field to source.readByteArray(length.toInt()))
                                }
                            }

                            else -> {
                                throw ProtocolException("unsupported wire type")
                            }
                        }
                    }
                }
            } catch (_: EOFException) {
                throw ProtocolException("truncated reply")
            }
        }
}

private class Position {
    var value = 0L
}

private fun Source.varint(position: Position): Long {
    var result = 0L
    var shift = 0
    while (true) {
        if (shift >= Long.SIZE_BITS) throw ProtocolException("varint too long")
        val byte = readByte().toUByte().toLong()
        position.value++
        result = result or ((byte and VARINT_PAYLOAD_MASK) shl shift)
        if (byte and VARINT_CONTINUES == 0L) return result
        shift += VARINT_PAYLOAD_BITS
    }
}

private fun Source.skipFixed(
    count: Int,
    position: Position,
) {
    skip(count.toLong())
    position.value += count
}

/** What Actual's own sync endpoint accepts in one request, so no message it holds can be larger. */
private const val MAX_MESSAGE_BYTES = 20 * 1024 * 1024

/** The messages of a reply read from a file are asked for through its envelopes, never through this list. */
private object UnreadMessages : AbstractList<MessageEnvelope>() {
    override val size: Int get() = error("A reply kept in a file is read through its envelopes")

    override fun get(index: Int): MessageEnvelope = error("A reply kept in a file is read through its envelopes")

    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = 0

    override fun toString(): String = "in a file"
}
