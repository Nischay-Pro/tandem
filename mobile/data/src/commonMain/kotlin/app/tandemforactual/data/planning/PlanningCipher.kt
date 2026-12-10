package app.tandemforactual.data.planning

import app.tandemforactual.data.inbox.toHex
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.random.CryptographyRandom

/**
 * Seals planning data with AES-256-GCM under a random per-budget key. Every sealed value carries an identity as
 * associated data, so it can't be replayed under another budget, record, timestamp or field.
 */
@OptIn(DelicateCryptographyApi::class)
class PlanningCipher(
    key: ByteArray,
) {
    init {
        require(key.size == KEY_BYTES) { "Planning keys are 32 bytes." }
    }

    private val cipher =
        CryptographyProvider.Default
            .get(AES.GCM)
            .keyDecoder()
            .decodeFromByteArrayBlocking(AES.Key.Format.RAW, key)
            .cipher()

    private val cellKey = PlanningKeys.hkdf(key, ByteArray(0), CELL_INFO.encodeToByteArray())

    fun seal(
        plaintext: ByteArray,
        identity: String,
    ): Pair<ByteArray, ByteArray> {
        val iv = CryptographyRandom.nextBytes(IV_BYTES)
        return iv to cipher.encryptWithIvBlocking(iv, plaintext, identity.encodeToByteArray())
    }

    fun open(
        iv: ByteArray,
        ciphertext: ByteArray,
        identity: String,
    ): ByteArray = cipher.decryptWithIvBlocking(iv, ciphertext, identity.encodeToByteArray())

    /**
     * The opaque id extension sync keeps one message per: the same for every device holding this key, and meaningless
     * to the service, which never learns the record or field.
     */
    fun cell(
        budgetId: String,
        recordType: String,
        recordId: String,
        field: String,
    ): String = PlanningKeys.hmac(cellKey, "$budgetId|$recordType|$recordId|$field".encodeToByteArray()).copyOf(CELL_BYTES).toHex()

    companion object {
        const val KEY_BYTES = 32
        private const val IV_BYTES = 12
        private const val CELL_BYTES = 16
        private const val CELL_INFO = "tandem-planning-cell/v2"

        fun newKey(): ByteArray = CryptographyRandom.nextBytes(KEY_BYTES)

        /** A record as this device keeps it, rebuilt from its messages. */
        internal fun recordIdentity(
            budgetId: String,
            recordId: String,
            recordType: String,
        ) = "tandem-planning-record/v2|$budgetId|$recordId|$recordType"

        /** One message: the budget, its timestamp and the cell it changes. */
        internal fun messageIdentity(
            budgetId: String,
            timestamp: String,
            cell: String,
        ) = "tandem-planning-message/v2|$budgetId|$timestamp|$cell"
    }
}
