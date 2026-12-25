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
     * crypto provider may buffer the ciphertext until its tag is checked, so about three times the file's size is
     * needed in memory at once (a desktop JDK needs two; the safe side is assumed for Android's provider). A file
     * that can't fit in [available] is refused before anything is allocated, and one that doesn't decrypt, such as an
     * empty or cut-off one, is a [BrokenDownloadException].
     */
    fun decryptFile(
        path: String,
        target: String,
        meta: JsonObject,
        available: Long = memoryForBudgetFiles(),
    ) {
        val tag = Base64.decode(meta.text("authTag"))
        val iv = Base64.decode(meta.text("iv"))
        val length = checkNotNull(SystemFileSystem.metadataOrNull(Path(path))) { "The downloaded budget file is missing." }.size
        if (length * CIPHER_COPIES + tag.size + HEAP_SLACK_BYTES > available) {
            throw NotEnoughMemoryException("This encrypted budget is too large to open on this device.")
        }
        val size = length.toInt()
        val sealed = ByteArray(size + tag.size)
        SystemFileSystem.source(Path(path)).buffered().use { it.readTo(sealed, 0, size) }
        tag.copyInto(sealed, size)
        val plain = cipherFailureAsBrokenDownload { cipher.decryptWithIvBlocking(iv, sealed) }
        SystemFileSystem.sink(Path(target)).buffered().use { it.write(plain) }
    }

    /** Whether this key opens the server's test message, which is how Actual checks a password. */
    internal fun opens(test: EncryptedData): Boolean = runCatching { decrypt(test) }.isSuccess

    companion object {
        private const val HEAP_SLACK_BYTES = 8L shl 20
        private const val CIPHER_COPIES = 3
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
