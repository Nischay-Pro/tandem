package app.tandemforactual.data.inbox

import app.tandemforactual.data.planning.PlanningKeys
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.EC
import dev.whyoleg.cryptography.algorithms.ECDH
import dev.whyoleg.cryptography.algorithms.SHA256
import dev.whyoleg.cryptography.random.CryptographyRandom

/**
 * A budget's inbox key pair. [publicKey] is the uncompressed P-384 point, followed by the ML-KEM-768 public key when the
 * pair is hybrid; [privateKey] is PKCS#8 P-384 and [mlKemPrivateKey] the platform's ML-KEM key, both kept only in the vault.
 */
class InboxKeyPair(
    val keyId: String,
    val publicKey: ByteArray,
    val privateKey: ByteArray,
    val mlKemPrivateKey: ByteArray?,
) {
    val isHybrid: Boolean get() = mlKemPrivateKey != null
}

/** What a sealed entry says about itself without opening it. */
data class SealedHeader(
    val keyId: String,
    val entryId: String,
)

/** A sealed entry, opened. */
class OpenedEntry(
    val entryId: String,
    val payload: ByteArray,
)

class SealedEntryException : IllegalArgumentException("This entry is damaged or wasn't sealed for this budget.")

/** A hybrid entry reached a device without ML-KEM yet; it isn't damaged and opens once ML-KEM is there. */
class MlKemUnavailableException : IllegalStateException("ML-KEM isn't available yet to open this entry.")

/**
 * Sealed boxes for the automation inbox. Each entry gets its own ephemeral P-384 key and, for a hybrid budget key, its
 * own ML-KEM-768 encapsulation. HKDF-SHA256 over both shared secrets, bound to the budget, key id, both ciphertexts and
 * both public keys, gives a one-use AES-256-GCM key that stays safe while either half holds. The whole header and the
 * budget id are authenticated, so an entry can't be moved to another budget, key or entry id.
 */
@OptIn(DelicateCryptographyApi::class)
object SealedBox {
    const val P384_VERSION: Byte = 2
    const val HYBRID_VERSION: Byte = 3
    private const val POINT_BYTES = 97
    private const val MLKEM_KEY_BYTES = 1184
    private const val MLKEM_CIPHERTEXT_BYTES = 1088
    private const val TAG_BYTES = 16
    private const val KEY_ID_AT = 1
    private const val ENTRY_ID_AT = KEY_ID_AT + ID_BYTES
    private const val POINT_AT = ENTRY_ID_AT + ID_BYTES
    private const val MLKEM_AT = POINT_AT + POINT_BYTES
    private const val P384_HEADER_BYTES = MLKEM_AT + NONCE_BYTES
    private const val HYBRID_HEADER_BYTES = MLKEM_AT + MLKEM_CIPHERTEXT_BYTES + NONCE_BYTES

    private val ecdh get() = CryptographyProvider.Default.get(ECDH)

    /** A new pair, hybrid when [kem] is there. */
    fun newKeyPair(kem: MlKem?): InboxKeyPair {
        val pair = ecdh.keyPairGenerator(EC.Curve.P384).generateKeyBlocking()
        val mlKem = kem?.newKeyPair()
        val publicKey = pair.publicKey.encodeToByteArrayBlocking(EC.PublicKey.Format.RAW) + (mlKem?.publicKey ?: ByteArray(0))
        val privateKey = pair.privateKey.encodeToByteArrayBlocking(EC.PrivateKey.Format.DER)
        return InboxKeyPair(keyId(publicKey), publicKey, privateKey, mlKem?.privateKey)
    }

    fun keyId(publicKey: ByteArray): String =
        CryptographyProvider.Default
            .get(SHA256)
            .hasher()
            .hashBlocking(publicKey)
            .copyOf(ID_BYTES)
            .toHex()

    fun newEntryId(): String = CryptographyRandom.nextBytes(ID_BYTES).toHex()

    /**
     * Seals [payload] as version 3 when [publicKey] has an ML-KEM part and [kem] is there, and as P-384-only version 2
     * otherwise.
     */
    fun seal(
        publicKey: ByteArray,
        budgetId: String,
        entryId: String,
        payload: ByteArray,
        kem: MlKem?,
    ): ByteArray {
        require(publicKey.size == POINT_BYTES || publicKey.size == POINT_BYTES + MLKEM_KEY_BYTES) { "Not an inbox public key." }
        val recipient = p384PublicKey(publicKey.copyOf(POINT_BYTES))
        val ephemeral = ecdh.keyPairGenerator(EC.Curve.P384).generateKeyBlocking()
        val point = ephemeral.publicKey.encodeToByteArrayBlocking(EC.PublicKey.Format.RAW)
        val shared = ephemeral.privateKey.sharedSecretGenerator().generateSharedSecretToByteArrayBlocking(recipient)
        val mlKem = kem?.takeIf { publicKey.size > POINT_BYTES }?.encapsulate(publicKey.copyOfRange(POINT_BYTES, publicKey.size))
        require(mlKem == null || mlKem.ciphertext.size == MLKEM_CIPHERTEXT_BYTES) { "Not an ML-KEM-768 ciphertext." }
        val version = if (mlKem == null) P384_VERSION else HYBRID_VERSION
        val keyId = keyId(publicKey)
        val ciphertext = mlKem?.ciphertext ?: ByteArray(0)
        val nonce = CryptographyRandom.nextBytes(NONCE_BYTES)
        val header = byteArrayOf(version) + keyId.hexBytes() + entryId.hexBytes() + point + ciphertext + nonce
        val key = entryKey(version, shared + (mlKem?.sharedSecret ?: ByteArray(0)), point + ciphertext, publicKey, budgetId, keyId)
        return header + aes(key).encryptWithIvBlocking(nonce, payload, header + budgetId.encodeToByteArray())
    }

    /** The key and entry ids of [sealed], or null when it isn't a version Tandem can read. */
    fun header(sealed: ByteArray): SealedHeader? {
        val size = sealed.firstOrNull()?.let(::headerBytes) ?: return null
        if (sealed.size < size + TAG_BYTES) return null
        return SealedHeader(
            sealed.copyOfRange(KEY_ID_AT, ENTRY_ID_AT).toHex(),
            sealed.copyOfRange(ENTRY_ID_AT, POINT_AT).toHex(),
        )
    }

    fun open(
        pair: InboxKeyPair,
        budgetId: String,
        sealed: ByteArray,
        kem: MlKem?,
    ): OpenedEntry {
        val header = header(sealed)?.takeIf { it.keyId == pair.keyId } ?: throw SealedEntryException()
        val version = sealed[0]
        requireKem(version, kem)
        return try {
            val headerBytes = checkNotNull(headerBytes(version))
            val point = sealed.copyOfRange(POINT_AT, MLKEM_AT)
            val ciphertext = sealed.copyOfRange(MLKEM_AT, headerBytes - NONCE_BYTES)
            val ephemeral = p384PublicKey(point)
            val shared =
                ecdh
                    .privateKeyDecoder(EC.Curve.P384)
                    .decodeFromByteArrayBlocking(EC.PrivateKey.Format.DER, pair.privateKey)
                    .sharedSecretGenerator()
                    .generateSharedSecretToByteArrayBlocking(ephemeral)
            val mlKemShared = if (version == HYBRID_VERSION) decapsulate(kem, pair, ciphertext) else ByteArray(0)
            val head = sealed.copyOf(headerBytes)
            val key = entryKey(version, shared + mlKemShared, point + ciphertext, pair.publicKey, budgetId, pair.keyId)
            val body = sealed.copyOfRange(headerBytes, sealed.size)
            OpenedEntry(header.entryId, aes(key).decryptWithIvBlocking(head.nonce(), body, head + budgetId.encodeToByteArray()))
        } catch (_: Exception) {
            throw SealedEntryException()
        }
    }

    /** A hybrid entry needs ML-KEM to open; without it the entry waits instead of counting as damaged. */
    private fun requireKem(
        version: Byte,
        kem: MlKem?,
    ) {
        if (version == HYBRID_VERSION && kem == null) throw MlKemUnavailableException()
    }

    private fun decapsulate(
        kem: MlKem?,
        pair: InboxKeyPair,
        ciphertext: ByteArray,
    ) = checkNotNull(kem).decapsulate(checkNotNull(pair.mlKemPrivateKey), ciphertext)

    private fun headerBytes(version: Byte): Int? =
        when (version) {
            P384_VERSION -> P384_HEADER_BYTES
            HYBRID_VERSION -> HYBRID_HEADER_BYTES
            else -> null
        }

    private fun entryKey(
        version: Byte,
        secrets: ByteArray,
        transcript: ByteArray,
        publicKey: ByteArray,
        budgetId: String,
        keyId: String,
    ): ByteArray {
        val recipient = if (version == HYBRID_VERSION) publicKey else publicKey.copyOf(POINT_BYTES)
        return PlanningKeys.hkdf(secrets, transcript + recipient, "tandem-inbox/v$version|$budgetId|$keyId".encodeToByteArray())
    }
}

internal fun ByteArray.toHex() = joinToString("") { (it.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0') }

private fun p384PublicKey(point: ByteArray) =
    CryptographyProvider.Default
        .get(ECDH)
        .publicKeyDecoder(EC.Curve.P384)
        .decodeFromByteArrayBlocking(EC.PublicKey.Format.RAW, point)

@OptIn(DelicateCryptographyApi::class)
private fun aes(key: ByteArray) =
    CryptographyProvider.Default
        .get(AES.GCM)
        .keyDecoder()
        .decodeFromByteArrayBlocking(AES.Key.Format.RAW, key)
        .cipher()

private fun ByteArray.nonce() = copyOfRange(size - NONCE_BYTES, size)

private fun String.hexBytes(): ByteArray {
    require(length == ID_BYTES * 2 && all { it in '0'..'9' || it in 'a'..'f' }) { "Ids are 16 bytes of lowercase hex." }
    return ByteArray(ID_BYTES) { substring(it * 2, it * 2 + 2).toInt(HEX_RADIX).toByte() }
}

private const val ID_BYTES = 16
private const val NONCE_BYTES = 12
private const val BYTE_MASK = 0xff
private const val HEX_RADIX = 16
