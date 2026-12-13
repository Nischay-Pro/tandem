package app.tandemforactual.data.planning

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.HMAC
import dev.whyoleg.cryptography.algorithms.SHA256
import dev.whyoleg.cryptography.random.CryptographyRandom

/** What a shared planning key is wrapped under, so a device that can't open it knows which secret to ask for. */
enum class PlanningKeyWrapping { BUDGET_KEY, RECOVERY_KEY }

/** A budget's planning key as other devices receive it: wrapped, never in the clear. */
data class WrappedPlanningKey(
    val keyId: String,
    val wrappedKey: ByteArray,
    val wrapSalt: ByteArray,
    val keyCheck: ByteArray,
) {
    /**
     * What the key is wrapped under, from the salt's first byte, or null when the salt doesn't say. The salt feeds the
     * wrapping key, so changing that byte stops the key from opening.
     */
    val wrapping: PlanningKeyWrapping?
        get() = wrapSalt.takeIf { it.size == SALT_BYTES + 1 }?.let { PlanningKeyWrapping.entries.getOrNull(it[0] - 1) }

    override fun equals(other: Any?): Boolean =
        other is WrappedPlanningKey &&
            keyId == other.keyId &&
            wrappedKey.contentEquals(other.wrappedKey) &&
            wrapSalt.contentEquals(other.wrapSalt) &&
            keyCheck.contentEquals(other.keyCheck)

    override fun hashCode(): Int = keyId.hashCode() * 31 + keyCheck.contentHashCode()
}

/** This device's secret can't unwrap the shared planning key whose id is [keyId], wrapped under [wrapping] when known. */
open class PlanningKeyMismatchException(
    val keyId: String,
    val wrapping: PlanningKeyWrapping?,
) : IllegalStateException("This device's key can't unwrap the budget's planning key.")

/**
 * Wraps a budget's random planning key for other devices. The wrapping key comes from HKDF-SHA256 over a secret every
 * member already holds: the Actual budget key for encrypted budgets, or a recovery key otherwise. Changing the Actual
 * password only re-wraps; the planning key and its records stay the same.
 */
@OptIn(DelicateCryptographyApi::class)
object PlanningKeys {
    private const val INFO = "tandem-planning-key/v1"
    private const val RECOVERY_INFO = "tandem-planning-recovery/v1"
    private const val CHECK_BYTES = 16
    private const val HEX_RADIX = 16
    private const val BYTE_MASK = 0xff

    fun hkdf(
        secret: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int = 32,
    ): ByteArray {
        val prk = hmac(salt.takeIf { it.isNotEmpty() } ?: ByteArray(32), secret)
        val out = ArrayList<Byte>()
        var block = ByteArray(0)
        var counter = 1
        while (out.size < length) {
            block = hmac(prk, block + info + counter.toByte())
            out += block.toList()
            counter++
        }
        return out.take(length).toByteArray()
    }

    internal fun hmac(
        key: ByteArray,
        data: ByteArray,
    ): ByteArray =
        CryptographyProvider.Default
            .get(HMAC)
            .keyDecoder(SHA256)
            .decodeFromByteArrayBlocking(HMAC.Key.Format.RAW, key)
            .signatureGenerator()
            .generateSignatureBlocking(data)

    /** A short value that lets devices tell whether they hold the same key without revealing it. */
    fun check(key: ByteArray): ByteArray = hmac(key, "tandem-planning-check".encodeToByteArray()).copyOf(CHECK_BYTES)

    fun keyId(key: ByteArray): String = check(key).toHex()

    /**
     * The recovery key that wraps [planningKey] once Actual stops encrypting the budget. Every device holding the planning
     * key arrives at the same one, so devices re-wrapping at once agree; anyone with it already has the planning key.
     */
    fun recoveryKeyFor(
        planningKey: ByteArray,
        budgetId: String,
    ): ByteArray = hkdf(planningKey, budgetId.encodeToByteArray(), RECOVERY_INFO.encodeToByteArray())

    fun wrap(
        planningKey: ByteArray,
        secret: ByteArray,
        budgetId: String,
        wrapping: PlanningKeyWrapping,
    ): WrappedPlanningKey {
        val salt = byteArrayOf((wrapping.ordinal + 1).toByte()) + CryptographyRandom.nextBytes(SALT_BYTES)
        val iv = CryptographyRandom.nextBytes(12)
        val sealed =
            aes(
                hkdf(secret, salt, "$INFO|$budgetId".encodeToByteArray()),
            ).encryptWithIvBlocking(iv, planningKey, budgetId.encodeToByteArray())
        return WrappedPlanningKey(keyId(planningKey), iv + sealed, salt, check(planningKey))
    }

    fun unwrap(
        wrapped: WrappedPlanningKey,
        secret: ByteArray,
        budgetId: String,
    ): ByteArray {
        val kek = hkdf(secret, wrapped.wrapSalt, "$INFO|$budgetId".encodeToByteArray())
        val key =
            runCatching {
                aes(
                    kek,
                ).decryptWithIvBlocking(
                    wrapped.wrappedKey.copyOf(12),
                    wrapped.wrappedKey.copyOfRange(12, wrapped.wrappedKey.size),
                    budgetId.encodeToByteArray(),
                )
            }.getOrElse { throw PlanningKeyMismatchException(wrapped.keyId, wrapped.wrapping) }
        if (!check(key).contentEquals(wrapped.keyCheck)) throw PlanningKeyMismatchException(wrapped.keyId, wrapped.wrapping)
        return key
    }

    private fun aes(key: ByteArray) =
        CryptographyProvider.Default
            .get(AES.GCM)
            .keyDecoder()
            .decodeFromByteArrayBlocking(AES.Key.Format.RAW, key)
            .cipher()

    private fun ByteArray.toHex() = joinToString("") { (it.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0') }
}

private const val SALT_BYTES = 16
