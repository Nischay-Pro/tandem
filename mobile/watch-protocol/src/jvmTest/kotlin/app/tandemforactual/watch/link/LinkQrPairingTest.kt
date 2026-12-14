package app.tandemforactual.watch.link

import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive

class LinkQrPairingTest {
    private val attacker = testKeyPair(ByteArray(32) { if (it == 0) 1 else 0x55 })

    private suspend fun Rig.failedPairing(): LinkFailure = assertFailsWith<LinkException> { pairWatch(PairingMethod.QR_CODE) }.failure

    private suspend fun Rig.assertRefusedEveryTime() {
        val window = openPairing()
        repeat(MAX_PAIRING_ATTEMPTS) {
            assertEquals(PairingStatus.WAITING, window.status.value)
            assertEquals(LinkFailure.CLOSED, failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, outcomes.receive())
        }
        assertEquals(PairingStatus.TOO_MANY_ATTEMPTS, window.status.value)
        assertEquals(LinkFailure.BUSY, failedPairing())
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

            rig.assertRefusedEveryTime()
        }

    @Test
    fun somethingElseScannedIsRefused() =
        runTest {
            val rig = Rig(this)
            rig.relay.edit = { "https://example.com/" }

            rig.assertRefusedEveryTime()
        }

    @Test
    fun aWatchKeyThatDoesNotMatchTheScannedCommitmentIsRefused() =
        runTest {
            val share = PairingShare(attacker.publicKey, ByteArray(NONCE_BYTES) { 0x33 })
            val swapHello =
                editBody("pair_hello") { replace("c", pairingCommit(share, Base64.decode(it.getValue("q").jsonPrimitive.content)))(it) }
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
            val other = pairingCommit(PairingShare(attacker.publicKey, ByteArray(NONCE_BYTES)), ByteArray(KEM_PUBLIC_KEY_BYTES))
            rig.relay.edit = { PairingQr(checkNotNull(decodePairingQr(it)).secret, other).encode() }

            rig.assertRefusedEveryTime()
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
    fun aPhoneKeySwappedInTheMiddleFailsAScannedPairing() =
        runTest {
            val rig = Rig(this, phoneSide = editBody("pair_key", replace("k", attacker.publicKey)))
            rig.openPairing()

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertTrue(rig.keys.stored.isEmpty())
        }
}
