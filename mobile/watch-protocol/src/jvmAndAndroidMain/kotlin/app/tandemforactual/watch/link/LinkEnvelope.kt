package app.tandemforactual.watch.link

import app.tandemforactual.watch.watchJson
import kotlin.io.encoding.Base64
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** One message and the request it answers; [message] is null for a type this side doesn't know. */
internal class Envelope(
    val id: Int,
    val message: LinkMessage?,
)

private const val TYPE = "t"
private const val ID = "id"
private const val BODY = "b"

private val discriminator = watchJson.configuration.classDiscriminator
private val knownTypes =
    LinkMessage
        .serializer()
        .descriptor
        .getElementDescriptor(1)
        .elementNames
        .toSet()

internal fun encodeEnvelope(
    id: Int,
    message: LinkMessage,
): ByteArray {
    val tagged = watchJson.encodeToJsonElement(LinkMessage.serializer(), message).jsonObject
    val envelope =
        buildJsonObject {
            put(TYPE, checkNotNull(tagged[discriminator]))
            put(ID, id)
            put(BODY, JsonObject(tagged - discriminator))
        }
    return watchJson.encodeToString(JsonObject.serializer(), envelope).encodeToByteArray()
}

internal fun decodeEnvelope(bytes: ByteArray): Envelope =
    try {
        val root = watchJson.parseToJsonElement(bytes.decodeToString()).jsonObject
        val type = (root[TYPE] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: linkFailure(LinkFailure.MALFORMED)
        val id = (root[ID] as? JsonPrimitive)?.intOrNull ?: 0
        val message =
            type.takeIf { it in knownTypes }?.let {
                val body = root[BODY]?.jsonObject ?: JsonObject(emptyMap())
                watchJson.decodeFromJsonElement(LinkMessage.serializer(), JsonObject(body + (discriminator to JsonPrimitive(it))))
            }
        Envelope(id, message)
    } catch (e: IllegalArgumentException) {
        linkFailure(LinkFailure.MALFORMED, e)
    }

internal object Base64Bytes : KSerializer<ByteArray> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("app.tandemforactual.watch.link.Bytes", PrimitiveKind.STRING)

    override fun serialize(
        encoder: Encoder,
        value: ByteArray,
    ) = encoder.encodeString(Base64.encode(value))

    override fun deserialize(decoder: Decoder): ByteArray = Base64.decode(decoder.decodeString())
}
