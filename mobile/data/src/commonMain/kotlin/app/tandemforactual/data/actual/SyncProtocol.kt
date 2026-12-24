package app.tandemforactual.data.actual

/** One field change in Actual's sync protocol. Values use Actual's typed encoding, such as `N:-5000` or `S:name`. */
data class ActualMessage(
    val dataset: String,
    val row: String,
    val column: String,
    val value: String,
)

data class MessageEnvelope(
    val timestamp: String,
    val isEncrypted: Boolean,
    val content: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is MessageEnvelope && timestamp == other.timestamp && isEncrypted == other.isEncrypted && content.contentEquals(other.content)

    override fun hashCode(): Int = (timestamp.hashCode() * 31 + isEncrypted.hashCode()) * 31 + content.contentHashCode()
}

data class EncryptedData(
    val iv: ByteArray,
    val authTag: ByteArray,
    val data: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is EncryptedData && iv.contentEquals(other.iv) && authTag.contentEquals(other.authTag) && data.contentEquals(other.data)

    override fun hashCode(): Int = (iv.contentHashCode() * 31 + authTag.contentHashCode()) * 31 + data.contentHashCode()
}

data class SyncRequest(
    val messages: List<MessageEnvelope> = emptyList(),
    val fileId: String = "",
    val groupId: String = "",
    val keyId: String = "",
    val since: String = "",
)

/** [envelopes] is what to read the messages from; for a response decoded lazily it parses them one at a time from the body. */
data class SyncResponse(
    val messages: List<MessageEnvelope>,
    val merkle: String,
    val envelopes: Iterable<MessageEnvelope> = messages,
)

class ProtocolException(
    message: String,
) : IllegalArgumentException(message)

/** Encodes and decodes the protobuf messages in Actual's `sync.proto`, byte for byte as Actual's own client. */
object SyncProtocol {
    private const val MESSAGE_DATASET = 1
    private const val MESSAGE_ROW = 2
    private const val MESSAGE_COLUMN = 3
    private const val MESSAGE_VALUE = 4
    private const val ENVELOPE_TIMESTAMP = 1
    private const val ENVELOPE_ENCRYPTED = 2
    private const val ENVELOPE_CONTENT = 3
    private const val ENCRYPTED_IV = 1
    private const val ENCRYPTED_AUTH_TAG = 2
    private const val ENCRYPTED_DATA = 3
    private const val REQUEST_MESSAGES = 1
    private const val REQUEST_FILE_ID = 2
    private const val REQUEST_GROUP_ID = 3
    private const val REQUEST_KEY_ID = 5
    private const val REQUEST_SINCE = 6
    internal const val RESPONSE_MESSAGES = 1
    internal const val RESPONSE_MERKLE = 2

    fun encode(message: ActualMessage): ByteArray =
        ProtoWriter()
            .string(MESSAGE_DATASET, message.dataset)
            .string(MESSAGE_ROW, message.row)
            .string(MESSAGE_COLUMN, message.column)
            .string(MESSAGE_VALUE, message.value)
            .bytes()

    fun decodeMessage(bytes: ByteArray): ActualMessage {
        var dataset = ""
        var row = ""
        var column = ""
        var value = ""
        ProtoReader(bytes).forEachField { field, reader ->
            when (field) {
                MESSAGE_DATASET -> dataset = reader.string()
                MESSAGE_ROW -> row = reader.string()
                MESSAGE_COLUMN -> column = reader.string()
                MESSAGE_VALUE -> value = reader.string()
                else -> reader.skip()
            }
        }
        return ActualMessage(dataset, row, column, value)
    }

    fun encode(envelope: MessageEnvelope): ByteArray =
        ProtoWriter()
            .string(ENVELOPE_TIMESTAMP, envelope.timestamp)
            .bool(ENVELOPE_ENCRYPTED, envelope.isEncrypted)
            .bytes(ENVELOPE_CONTENT, envelope.content)
            .bytes()

    fun decodeEnvelope(bytes: ByteArray): MessageEnvelope {
        var timestamp = ""
        var encrypted = false
        var content = ByteArray(0)
        ProtoReader(bytes).forEachField { field, reader ->
            when (field) {
                ENVELOPE_TIMESTAMP -> timestamp = reader.string()
                ENVELOPE_ENCRYPTED -> encrypted = reader.varint() != 0L
                ENVELOPE_CONTENT -> content = reader.lengthDelimited()
                else -> reader.skip()
            }
        }
        return MessageEnvelope(timestamp, encrypted, content)
    }

    fun encode(data: EncryptedData): ByteArray =
        ProtoWriter()
            .bytes(ENCRYPTED_IV, data.iv)
            .bytes(ENCRYPTED_AUTH_TAG, data.authTag)
            .bytes(ENCRYPTED_DATA, data.data)
            .bytes()

    fun decodeEncryptedData(bytes: ByteArray): EncryptedData {
        var iv = ByteArray(0)
        var tag = ByteArray(0)
        var data = ByteArray(0)
        ProtoReader(bytes).forEachField { field, reader ->
            when (field) {
                ENCRYPTED_IV -> iv = reader.lengthDelimited()
                ENCRYPTED_AUTH_TAG -> tag = reader.lengthDelimited()
                ENCRYPTED_DATA -> data = reader.lengthDelimited()
                else -> reader.skip()
            }
        }
        return EncryptedData(iv, tag, data)
    }

    fun encode(request: SyncRequest): ByteArray {
        val writer = ProtoWriter()
        request.messages.forEach { writer.message(REQUEST_MESSAGES, encode(it)) }
        return writer
            .string(REQUEST_FILE_ID, request.fileId)
            .string(REQUEST_GROUP_ID, request.groupId)
            .string(REQUEST_KEY_ID, request.keyId)
            .string(REQUEST_SINCE, request.since)
            .bytes()
    }

    fun decodeRequest(bytes: ByteArray): SyncRequest {
        val messages = mutableListOf<MessageEnvelope>()
        var fileId = ""
        var groupId = ""
        var keyId = ""
        var since = ""
        ProtoReader(bytes).forEachField { field, reader ->
            when (field) {
                REQUEST_MESSAGES -> messages += decodeEnvelope(reader.lengthDelimited())
                REQUEST_FILE_ID -> fileId = reader.string()
                REQUEST_GROUP_ID -> groupId = reader.string()
                REQUEST_KEY_ID -> keyId = reader.string()
                REQUEST_SINCE -> since = reader.string()
                else -> reader.skip()
            }
        }
        return SyncRequest(messages, fileId, groupId, keyId, since)
    }

    fun encode(response: SyncResponse): ByteArray {
        val writer = ProtoWriter()
        response.messages.forEach { writer.message(RESPONSE_MESSAGES, encode(it)) }
        return writer.string(RESPONSE_MERKLE, response.merkle).bytes()
    }

    fun decodeResponse(bytes: ByteArray): SyncResponse {
        val messages = mutableListOf<MessageEnvelope>()
        var merkle = ""
        ProtoReader(bytes).forEachField { field, reader ->
            when (field) {
                RESPONSE_MESSAGES -> messages += decodeEnvelope(reader.lengthDelimited())
                RESPONSE_MERKLE -> merkle = reader.string()
                else -> reader.skip()
            }
        }
        return SyncResponse(messages, merkle)
    }
}

/** Like [decodeResponse], but the messages are parsed from [bytes] as they are read, so none are held beside it. */
fun SyncProtocol.decodeResponseLazily(bytes: ByteArray): SyncResponse {
    var merkle = ""
    ProtoReader(bytes).forEachField { field, reader ->
        if (field == SyncProtocol.RESPONSE_MERKLE) merkle = reader.string() else reader.skip()
    }
    return SyncResponse(emptyList(), merkle, Iterable { responseEnvelopes(bytes) })
}

private fun SyncProtocol.responseEnvelopes(bytes: ByteArray): Iterator<MessageEnvelope> =
    iterator {
        val reader = ProtoReader(bytes)
        while (true) {
            val field = reader.nextField() ?: break
            if (field == SyncProtocol.RESPONSE_MESSAGES) yield(decodeEnvelope(reader.lengthDelimited())) else reader.skip()
        }
    }

private const val TAG_TYPE_BITS = 3
private const val WIRE_TYPE_MASK = 7L
private const val WIRE_VARINT = 0
private const val WIRE_FIXED_64 = 1
private const val WIRE_LENGTH_DELIMITED = 2
private const val WIRE_FIXED_32 = 5
private const val VARINT_PAYLOAD_BITS = 7
private const val VARINT_PAYLOAD_MASK = 0x7fL
private const val VARINT_CONTINUES = 0x80L
private const val BYTE_MASK = 0xffL

private class ProtoWriter {
    private var out = ByteArray(64)
    private var size = 0

    fun string(
        field: Int,
        value: String,
    ): ProtoWriter = if (value.isEmpty()) this else bytes(field, value.encodeToByteArray())

    fun bool(
        field: Int,
        value: Boolean,
    ): ProtoWriter {
        if (!value) return this
        varint((field shl TAG_TYPE_BITS).toLong())
        varint(1)
        return this
    }

    fun bytes(
        field: Int,
        value: ByteArray,
    ): ProtoWriter = if (value.isEmpty()) this else message(field, value)

    fun message(
        field: Int,
        value: ByteArray,
    ): ProtoWriter {
        varint(((field shl TAG_TYPE_BITS) or WIRE_LENGTH_DELIMITED).toLong())
        varint(value.size.toLong())
        ensure(value.size)
        value.copyInto(out, size)
        size += value.size
        return this
    }

    fun bytes(): ByteArray = out.copyOf(size)

    private fun ensure(extra: Int) {
        if (size + extra > out.size) out = out.copyOf(maxOf(out.size * 2, size + extra))
    }

    private fun put(byte: Byte) {
        ensure(1)
        out[size++] = byte
    }

    private fun varint(value: Long) {
        var v = value
        while (v and VARINT_PAYLOAD_MASK.inv() != 0L) {
            put(((v and VARINT_PAYLOAD_MASK) or VARINT_CONTINUES).toByte())
            v = v ushr VARINT_PAYLOAD_BITS
        }
        put(v.toByte())
    }
}

private class ProtoReader(
    private val bytes: ByteArray,
) {
    private var position = 0
    private var wireType = 0

    fun nextField(): Int? {
        if (position >= bytes.size) return null
        val tag = varint()
        wireType = (tag and WIRE_TYPE_MASK).toInt()
        return (tag ushr TAG_TYPE_BITS).toInt()
    }

    fun forEachField(handle: (Int, ProtoReader) -> Unit) {
        while (position < bytes.size) {
            val tag = varint()
            wireType = (tag and WIRE_TYPE_MASK).toInt()
            handle((tag ushr TAG_TYPE_BITS).toInt(), this)
        }
    }

    fun varint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            if (position >= bytes.size) throw ProtocolException("truncated varint")
            if (shift >= Long.SIZE_BITS) throw ProtocolException("varint too long")
            val b = bytes[position++].toLong() and BYTE_MASK
            result = result or ((b and VARINT_PAYLOAD_MASK) shl shift)
            if (b and VARINT_CONTINUES == 0L) return result
            shift += VARINT_PAYLOAD_BITS
        }
    }

    fun lengthDelimited(): ByteArray {
        if (wireType != WIRE_LENGTH_DELIMITED) throw ProtocolException("expected length-delimited field")
        val length = varint()
        if (length < 0 || length > bytes.size - position) throw ProtocolException("field length out of range")
        val start = position
        position += length.toInt()
        return bytes.copyOfRange(start, position)
    }

    fun string(): String = lengthDelimited().decodeToString()

    fun skip() {
        when (wireType) {
            WIRE_VARINT -> varint()
            WIRE_FIXED_64 -> advance(Long.SIZE_BYTES)
            WIRE_LENGTH_DELIMITED -> lengthDelimited()
            WIRE_FIXED_32 -> advance(Int.SIZE_BYTES)
            else -> throw ProtocolException("unsupported wire type $wireType")
        }
    }

    private fun advance(count: Int) {
        if (count > bytes.size - position) throw ProtocolException("truncated field")
        position += count
    }
}
