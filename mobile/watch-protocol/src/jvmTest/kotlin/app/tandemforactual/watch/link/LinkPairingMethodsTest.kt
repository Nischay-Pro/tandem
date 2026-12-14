package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class LinkPairingMethodsTest {
    private val attacker = testKeyPair(ByteArray(32) { if (it == 0) 1 else 0x55 })

    private suspend fun Rig.failedPairing(method: PairingMethod = PairingMethod.QR_CODE): LinkFailure =
        assertFailsWith<LinkException> { pairWatch(method) }.failure

    private suspend fun Rig.assertRefusedEveryTime(method: PairingMethod) {
        val window = openPairing()
        repeat(MAX_PAIRING_ATTEMPTS) {
            assertEquals(PairingStatus.WAITING, window.status.value)
            assertEquals(LinkFailure.CLOSED, failedPairing(method))
            assertEquals(LinkFailure.AUTHENTICATION, outcomes.receive())
        }
        assertEquals(PairingStatus.TOO_MANY_ATTEMPTS, window.status.value)
        assertEquals(LinkFailure.BUSY, failedPairing(method))
        assertTrue(keys.stored.isEmpty())
    }

    @Test
    fun aScannedQrCodeLinksWithNothingToCompare() =
        runTest {
            val rig = Rig(this)
            val window = rig.openPairing()

            val credentials = rig.pairWatch(PairingMethod.QR_CODE)

            val qr = assertNotNull(decodePairingQr(rig.relay.seen.single()))
            assertEquals(PAIRING_SECRET_BYTES, qr.secret.size)
            assertEquals(listOf(PairingMethod.QR_CODE), rig.relay.methods)
            assertContentEquals(credentials.key, rig.keys.stored.getValue(credentials.linkId))
            assertEquals(PairingStatus.LINKED, window.status.value)
            assertNull(rig.outcomes.receive())
            window.close()
            assertEquals(PairingStatus.LINKED, window.status.value)
        }

    @Test
    fun aQrCodeWithTheWrongSecretIsRefusedAndCounts() =
        runTest {
            val rig = Rig(this)
            rig.relay.edit = { text ->
                val qr = checkNotNull(decodePairingQr(text))
                PairingQr(qr.secret.copyOf().also { it[0] = (it[0] + 1).toByte() }, qr.commit).encode()
            }

            rig.assertRefusedEveryTime(PairingMethod.QR_CODE)
        }

    @Test
    fun somethingElseScannedIsRefused() =
        runTest {
            val rig = Rig(this)
            rig.relay.edit = { "https://example.com/" }

            rig.assertRefusedEveryTime(PairingMethod.QR_CODE)
        }

    @Test
    fun aWatchKeyThatDoesNotMatchTheScannedCommitmentIsRefused() =
        runTest {
            val share = PairingShare(attacker.publicKey, ByteArray(NONCE_BYTES) { 0x33 })
            val swapHello = editBody("pair_hello", replace("c", pairingCommit(share)))
            val swapReveal = editBody("pair_reveal") { replace("n", share.nonce)(replace("k", share.key)(it)) }
            val rig = Rig(this, watchSide = { swapReveal(swapHello(it)) })
            rig.openPairing()

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertEquals(listOf(PairingMethod.QR_CODE), rig.relay.methods)
            assertTrue(rig.keys.stored.isEmpty())
        }

    @Test
    fun aQrCodeCommittedToAnotherWatchKeyIsRefusedEvenWithItsSecret() =
        runTest {
            val rig = Rig(this)
            val other = pairingCommit(PairingShare(attacker.publicKey, ByteArray(NONCE_BYTES)))
            rig.relay.edit = { PairingQr(checkNotNull(decodePairingQr(it)).secret, other).encode() }

            rig.assertRefusedEveryTime(PairingMethod.QR_CODE)
        }

    @Test
    fun aQrCodeIsSingleUse() =
        runTest {
            val rig = Rig(this)
            val first = rig.pair(PairingMethod.QR_CODE)
            val used = rig.relay.seen.single()
            assertNull(rig.outcomes.receive())

            assertEquals(LinkFailure.BUSY, rig.failedPairing())
            assertEquals(LinkFailure.BUSY, rig.outcomes.receive())
            rig.server.openPairing { used }
            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertEquals(setOf(first.linkId), rig.keys.stored.keys)
        }

    @Test
    fun aTypedCodeLinksHoweverItIsTyped() =
        runTest {
            val rig = Rig(this)
            rig.relay.edit = { "${it.take(4).lowercase()} - ${it.drop(4)}" }
            val window = rig.openPairing()

            val credentials = rig.pairWatch(PairingMethod.TYPED_CODE)

            val code = rig.relay.seen.single()
            assertEquals(CODE_LENGTH, code.length)
            assertTrue(code.all { it in CODE_ALPHABET })
            assertEquals(listOf(PairingMethod.TYPED_CODE), rig.relay.methods)
            assertContentEquals(credentials.key, rig.keys.stored.getValue(credentials.linkId))
            assertEquals(PairingStatus.LINKED, window.status.value)
        }

    @Test
    fun aWrongTypedCodeIsRefusedAndCounts() =
        runTest {
            val rig = Rig(this)
            rig.relay.edit = { code -> code.drop(1) + code.first() }

            rig.assertRefusedEveryTime(PairingMethod.TYPED_CODE)
        }

    @Test
    fun aPhoneKeySwappedInTheMiddleChangesTheCode() =
        runTest {
            val clean = Rig(this, watchSeed = 11, phoneSeed = 12)
            clean.pair(PairingMethod.TYPED_CODE)
            val swapped = swappedPhoneKey(this)

            assertEquals(LinkFailure.CLOSED, swapped.failedPairing(PairingMethod.TYPED_CODE))
            assertNotEquals(clean.relay.seen.single(), swapped.relay.seen.single())
            assertEquals(LinkFailure.AUTHENTICATION, swapped.outcomes.receive())
            assertTrue(swapped.keys.stored.isEmpty())
        }

    @Test
    fun aPhoneKeySwappedInTheMiddleFailsAScannedPairing() =
        runTest {
            val swapped = swappedPhoneKey(this)

            assertEquals(LinkFailure.CLOSED, swapped.failedPairing(PairingMethod.QR_CODE))
            assertEquals(LinkFailure.AUTHENTICATION, swapped.outcomes.receive())
            assertTrue(swapped.keys.stored.isEmpty())
        }

    private fun swappedPhoneKey(scope: TestScope): Rig =
        Rig(scope, watchSeed = 11, phoneSeed = 12, phoneSide = editBody("pair_key", replace("k", attacker.publicKey))).also {
            it.openPairing()
        }
}
