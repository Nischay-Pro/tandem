package app.tandemforactual.data.actual

import dev.whyoleg.cryptography.BinarySize
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.PBKDF2
import dev.whyoleg.cryptography.algorithms.SHA512
import dev.whyoleg.cryptography.random.CryptographyRandom
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readTo
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * An Actual budget encryption key: PBKDF2-HMAC-SHA512 over the password, then AES-256-GCM with a 12-byte IV and a
 * 16-byte tag, matching Actual's `encryption-internals`.
 */
@OptIn(DelicateCryptographyApi::class, ExperimentalEncodingApi::class)
class ActualBudgetKey private constructor(
    override val keyId: String,
    private val raw: ByteArray,
) : ActualMessageCipher {
    private val cipher =
        CryptographyProvider.Default
            .get(AES.GCM)
            .keyDecoder()
            .decodeFromByteArrayBlocking(AES.Key.Format.RAW, raw)
            .cipher()

    val base64: String get() = Base64.encode(raw)

    /** The key material, for deriving keys bound to this budget; callers never store it. */
    val secret: ByteArray get() = raw.copyOf()

    override fun encrypt(plaintext: ByteArray): EncryptedData {
        val iv = CryptographyRandom.nextBytes(IV_BYTES)
        val sealed = cipher.encryptWithIvBlocking(iv, plaintext)
        return EncryptedData(iv, sealed.copyOfRange(sealed.size - TAG_BYTES, sealed.size), sealed.copyOfRange(0, sealed.size - TAG_BYTES))
    }

    override fun decrypt(data: EncryptedData): ByteArray = cipher.decryptWithIvBlocking(data.iv, data.data + data.authTag)

    /** Decrypts a value stored with Actual's `{iv, authTag}` metadata, such as a downloaded budget file. */
    fun decrypt(
        value: ByteArray,
        meta: JsonObject,
    ): ByteArray = decrypt(EncryptedData(Base64.decode(meta.text("iv")), Base64.decode(meta.text("authTag")), value))

    /**
     * Decrypts the file at [path], a downloaded budget file whose tag is in [meta], into the file at [target]. The
     * ciphertext and the plaintext are both held in memory at once, so this needs about twice the file's size.
     */
    fun decryptFile(
        path: String,
        target: String,
        meta: JsonObject,
    ) {
        val tag = Base64.decode(meta.text("authTag"))
        val iv = Base64.decode(meta.text("iv"))
        val size = checkNotNull(SystemFileSystem.metadataOrNull(Path(path))) { "The downloaded budget file is missing." }.size.toInt()
        val sealed = ByteArray(size + tag.size)
        SystemFileSystem.source(Path(path)).buffered().use { it.readTo(sealed, 0, size) }
        tag.copyInto(sealed, size)
        val plain = cipher.decryptWithIvBlocking(iv, sealed)
        SystemFileSystem.sink(Path(target)).buffered().use { it.write(plain) }
    }

    /** Whether this key opens the server's test message, which is how Actual checks a password. */
    internal fun opens(test: EncryptedData): Boolean = runCatching { decrypt(test) }.isSuccess

    companion object {
        internal const val IV_BYTES = 12
        internal const val TAG_BYTES = 16

        /** Slow on purpose, so call it off the main thread; [iterations] must be the ones the key was made with. */
        fun derive(
            keyId: String,
            password: String,
            salt: String,
            iterations: Int,
        ): ActualBudgetKey =
            ActualBudgetKey(
                keyId,
                CryptographyProvider.Default
                    .get(PBKDF2)
                    .secretDerivation(SHA512, iterations, with(BinarySize) { 32.bytes }, salt.encodeToByteArray())
                    .deriveSecretToByteArrayBlocking(password.encodeToByteArray()),
            )

        fun fromBase64(
            keyId: String,
            base64: String,
        ): ActualBudgetKey = ActualBudgetKey(keyId, Base64.decode(base64))

        private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content
    }
}
