package app.tandemforactual.data.inbox

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SealedBoxTest {
    private val kem = checkNotNull(platformMlKem())
    private val pair = SealedBox.newKeyPair(null)
    private val hybrid = SealedBox.newKeyPair(kem)
    private val entryId = SealedBox.newEntryId()
    private val payload = """{"amount":"-12.40","payee":"Corner Café"}""".encodeToByteArray()

    @Test
    fun opensOnlyWithTheBudgetsPrivateKey() {
        val sealed = SealedBox.seal(pair.publicKey, BUDGET, entryId, payload, kem)

        assertEquals(SealedBox.P384_VERSION, sealed[0])
        assertEquals(SealedHeader(pair.keyId, entryId), SealedBox.header(sealed))
        val opened = SealedBox.open(pair, BUDGET, sealed, null)
        assertEquals(entryId, opened.entryId)
        assertContentEquals(payload, opened.payload)
        assertFalse(sealed.decodeToString().contains("Corner"))
        assertFailsWith<SealedEntryException> { SealedBox.open(SealedBox.newKeyPair(null), BUDGET, sealed, null) }
        assertFailsWith<SealedEntryException> { SealedBox.open(pair, "other-budget", sealed, null) }
    }

    @Test
    fun hybridEntriesRoundTrip() {
        val sealed = SealedBox.seal(hybrid.publicKey, BUDGET, entryId, payload, kem)

        assertTrue(hybrid.isHybrid)
        assertFalse(pair.isHybrid)
        assertEquals(97 + 1184, hybrid.publicKey.size)
        assertEquals(SealedBox.HYBRID_VERSION, sealed[0])
        assertEquals(HYBRID_HEADER + payload.size + 16, sealed.size)
        assertEquals(SealedHeader(hybrid.keyId, entryId), SealedBox.header(sealed))
        assertContentEquals(payload, SealedBox.open(hybrid, BUDGET, sealed, kem).payload)
        assertFalse(sealed.decodeToString().contains("Corner"))
    }

    @Test
    fun hybridEntriesNeedBothPrivateKeysAndTheRightBudget() {
        val sealed = SealedBox.seal(hybrid.publicKey, BUDGET, entryId, payload, kem)
        val other = SealedBox.newKeyPair(kem)

        assertFailsWith<SealedEntryException> { SealedBox.open(hybrid, "other-budget", sealed, kem) }
        assertFailsWith<MlKemUnavailableException> { SealedBox.open(hybrid, BUDGET, sealed, null) }
        assertFailsWith<SealedEntryException> { SealedBox.open(other, BUDGET, sealed, kem) }
        val withoutMlKem = InboxKeyPair(hybrid.keyId, hybrid.publicKey, hybrid.privateKey, null)
        assertFailsWith<SealedEntryException> { SealedBox.open(withoutMlKem, BUDGET, sealed, kem) }
        val wrongP384 = InboxKeyPair(hybrid.keyId, hybrid.publicKey, other.privateKey, hybrid.mlKemPrivateKey)
        assertFailsWith<SealedEntryException> { SealedBox.open(wrongP384, BUDGET, sealed, kem) }
        val wrongMlKem = InboxKeyPair(hybrid.keyId, hybrid.publicKey, hybrid.privateKey, other.mlKemPrivateKey)
        assertFailsWith<SealedEntryException> { SealedBox.open(wrongMlKem, BUDGET, sealed, kem) }
    }

    @Test
    fun theEntryKeyNeedsBothSharedSecrets() {
        val known = KnownSecretMlKem(kem, ByteArray(32) { 1 })
        val sealed = SealedBox.seal(hybrid.publicKey, BUDGET, entryId, payload, known)

        assertContentEquals(payload, SealedBox.open(hybrid, BUDGET, sealed, known).payload)
        assertFailsWith<SealedEntryException> { SealedBox.open(hybrid, BUDGET, sealed, KnownSecretMlKem(kem, ByteArray(32) { 2 })) }
        val other = SealedBox.newKeyPair(kem)
        val wrongP384 = InboxKeyPair(hybrid.keyId, hybrid.publicKey, other.privateKey, hybrid.mlKemPrivateKey)
        assertFailsWith<SealedEntryException> { SealedBox.open(wrongP384, BUDGET, sealed, known) }
        val ciphertext = sealed.copyOf().also { it[700] = (it[700].toInt() xor 1).toByte() }
        assertFailsWith<SealedEntryException> { SealedBox.open(hybrid, BUDGET, ciphertext, known) }
    }

    @Test
    fun aHybridKeyWithoutMlKemOnThisDeviceStillSealsWithP384() {
        val sealed = SealedBox.seal(hybrid.publicKey, BUDGET, entryId, payload, null)

        assertEquals(SealedBox.P384_VERSION, sealed[0])
        assertEquals(hybrid.keyId, SealedBox.header(sealed)?.keyId)
        assertContentEquals(payload, SealedBox.open(hybrid, BUDGET, sealed, null).payload)
        assertContentEquals(payload, SealedBox.open(hybrid, BUDGET, sealed, kem).payload)
    }

    @Test
    fun everyEntryHasItsOwnEphemeralKeysAndNonce() {
        val first = SealedBox.seal(pair.publicKey, BUDGET, entryId, payload, null)
        val second = SealedBox.seal(pair.publicKey, BUDGET, entryId, payload, null)

        assertContentEquals(first.copyOf(33), second.copyOf(33))
        assertNotEquals(first.copyOfRange(33, 130).toList(), second.copyOfRange(33, 130).toList())
        assertNotEquals(first.copyOfRange(130, 142).toList(), second.copyOfRange(130, 142).toList())
        assertEquals(pair.keyId, SealedBox.keyId(pair.publicKey))
        assertEquals(hybrid.keyId, SealedBox.keyId(hybrid.publicKey))
        assertNotEquals(hybrid.keyId, SealedBox.keyId(hybrid.publicKey.copyOf(97)))
        assertEquals(32, SealedBox.newEntryId().length)

        val third = SealedBox.seal(hybrid.publicKey, BUDGET, entryId, payload, kem)
        val fourth = SealedBox.seal(hybrid.publicKey, BUDGET, entryId, payload, kem)
        assertNotEquals(third.copyOfRange(130, 1218).toList(), fourth.copyOfRange(130, 1218).toList())
    }

    @Test
    fun rejectsTamperedOrForeignEntries() {
        val sealed = SealedBox.seal(pair.publicKey, BUDGET, entryId, payload, null)

        listOf(0, 1, 17, 40, 100, 120, 130, sealed.size - 1).forEach { index ->
            val tampered = sealed.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertFailsWith<SealedEntryException> { SealedBox.open(pair, BUDGET, tampered, null) }
        }
        assertNull(SealedBox.header(sealed.copyOf(100)))
        assertNull(SealedBox.header(byteArrayOf(1) + sealed.copyOfRange(1, sealed.size)))
        assertNull(SealedBox.header(ByteArray(0)))
        val movedEntry = sealed.copyOf().also { it[20] = (it[20].toInt() xor 1).toByte() }
        assertNotEquals(entryId, SealedBox.header(movedEntry)?.entryId)
        assertFailsWith<SealedEntryException> { SealedBox.open(pair, BUDGET, movedEntry, null) }
    }

    @Test
    fun rejectsTamperingWithEveryHybridHeaderRegion() {
        val sealed = SealedBox.seal(hybrid.publicKey, BUDGET, entryId, payload, kem)

        listOf(0, 1, 17, 20, 40, 129, 130, 700, 1217, 1218, 1229, HYBRID_HEADER, sealed.size - 1).forEach { index ->
            val tampered = sealed.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertFailsWith<SealedEntryException> { SealedBox.open(hybrid, BUDGET, tampered, kem) }
        }
        assertNull(SealedBox.header(sealed.copyOf(HYBRID_HEADER + 15)))
        val asP384 = sealed.copyOf().also { it[0] = SealedBox.P384_VERSION }
        assertFailsWith<SealedEntryException> { SealedBox.open(hybrid, BUDGET, asP384, kem) }
        assertFailsWith<SealedEntryException> { SealedBox.open(hybrid, BUDGET, sealed.copyOf(HYBRID_HEADER + 16), kem) }
    }

    @Test
    fun refusesBadEntryIdsKeysAndCiphertexts() {
        assertFailsWith<IllegalArgumentException> { SealedBox.seal(pair.publicKey, BUDGET, "not-an-id", payload, null) }
        assertFailsWith<IllegalArgumentException> { SealedBox.seal(pair.publicKey, BUDGET, "G".repeat(32), payload, null) }
        assertFailsWith<IllegalArgumentException> { SealedBox.seal(pair.publicKey + byteArrayOf(1), BUDGET, entryId, payload, kem) }
        val shortCiphertext = KnownSecretMlKem(kem, ByteArray(32), ciphertextBytes = 1000)
        assertFailsWith<IllegalArgumentException> { SealedBox.seal(hybrid.publicKey, BUDGET, entryId, payload, shortCiphertext) }
    }

    private class KnownSecretMlKem(
        private val real: MlKem,
        private val secret: ByteArray,
        private val ciphertextBytes: Int = 1088,
    ) : MlKem {
        override fun newKeyPair(): MlKemKeyPair = real.newKeyPair()

        override fun encapsulate(publicKey: ByteArray): MlKemSecret = MlKemSecret(ByteArray(ciphertextBytes) { 3 }, secret)

        override fun decapsulate(
            privateKey: ByteArray,
            ciphertext: ByteArray,
        ): ByteArray = secret
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val HYBRID_HEADER = 1230
    }
}
