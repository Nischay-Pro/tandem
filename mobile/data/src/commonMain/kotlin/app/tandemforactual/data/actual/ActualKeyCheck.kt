package app.tandemforactual.data.actual

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Checks a budget password as Actual does, against the test message registered with the key: sealed bytes that only the
 * right password opens and, from Actual 27.1, the settings the key is derived with, as `kdf`.
 */
@OptIn(ExperimentalEncodingApi::class)
class ActualKeyCheck private constructor(
    private val salt: String,
    private val sealed: EncryptedData,
    private val iterations: Int,
) {
    /** The key [password] gives, or null when it doesn't open the test message. */
    fun unlock(
        keyId: String,
        password: String,
    ): ActualBudgetKey? = ActualBudgetKey.derive(keyId, password, salt, iterations).takeIf { it.opens(sealed) }

    companion object {
        /** What Actual derives a key with when its test message has no settings, as before 27.1. */
        const val LEGACY_ITERATIONS = 10_000

        /** Actual's own limit, so a bad value can't keep the device busy. */
        private const val MAX_ITERATIONS = 10_000_000
        private const val DERIVATION = "pbkdf2-sha512"
        private const val CIPHER = "aes-256-gcm"

        /** Reads a key's test message, or null when it's broken or asks for something Tandem can't do. */
        fun parse(
            testJson: String,
            salt: String,
        ): ActualKeyCheck? =
            try {
                require(salt.isNotEmpty())
                val test = Json.parseToJsonElement(testJson).jsonObject
                ActualKeyCheck(salt, sealed(test), iterations(test["kdf"]))
            } catch (_: IllegalArgumentException) {
                null
            }

        private fun sealed(test: JsonObject): EncryptedData {
            val meta = requireNotNull(test["meta"]).jsonObject
            require((meta["algorithm"] ?: JsonPrimitive(CIPHER)) == JsonPrimitive(CIPHER))
            return EncryptedData(
                iv = meta.bytes("iv").also { require(it.size == ActualBudgetKey.IV_BYTES) },
                authTag = meta.bytes("authTag").also { require(it.size == ActualBudgetKey.TAG_BYTES) },
                data = test.bytes("value"),
            )
        }

        private fun iterations(kdf: JsonElement?): Int {
            if (kdf == null || kdf == JsonNull) return LEGACY_ITERATIONS
            val settings = kdf.jsonObject
            require(settings["algorithm"] == JsonPrimitive(DERIVATION))
            val iterations = requireNotNull(settings["iterations"]).jsonPrimitive
            require(!iterations.isString)
            return iterations.content.toInt().also { require(it in LEGACY_ITERATIONS..MAX_ITERATIONS) }
        }

        private fun JsonObject.bytes(name: String): ByteArray = Base64.decode(requireNotNull(get(name)).jsonPrimitive.content)
    }
}
