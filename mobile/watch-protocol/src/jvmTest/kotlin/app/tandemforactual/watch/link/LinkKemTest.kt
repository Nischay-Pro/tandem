package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class LinkKemTest {
    private suspend fun Rig.failedPairing(method: PairingMethod): LinkFailure = assertFailsWith<LinkException> { pairWatch(method) }.failure

    private suspend fun Rig.failedSession(credentials: LinkCredentials): LinkFailure =
        assertFailsWith<LinkException> { client.connect(credentials) { summary(null) } }.failure

    @Test
    fun aTamperedPairingCiphertextFailsEitherWay() =
        runTest {
            PairingMethod.entries.forEach { method ->
                val rig = Rig(this, phoneSide = editBody("pair_key", flip("e")))
                rig.openPairing()

                assertEquals(LinkFailure.CLOSED, rig.failedPairing(method))
                assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
                assertTrue(rig.keys.stored.isEmpty())
            }
        }

    @Test
    fun aTamperedPairingKemKeyBreaksTheCommitment() =
        runTest {
            PairingMethod.entries.forEach { method ->
                val rig = Rig(this, watchSide = editBody("pair_hello", flip("q")))
                rig.openPairing()

                assertEquals(LinkFailure.CLOSED, rig.failedPairing(method))
                assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
                assertTrue(rig.relay.methods.isEmpty())
            }
        }

    @Test
    fun aKemKeyThatFailsTheModulusCheckIsMalformed() =
        runTest {
            val rig = Rig(this, watchSide = editBody("pair_hello", replace("q", ByteArray(KEM_PUBLIC_KEY_BYTES) { -1 })))
            rig.openPairing()

            assertEquals(LinkFailure.CLOSED, rig.failedPairing(PairingMethod.QR_CODE))
            assertEquals(LinkFailure.MALFORMED, rig.outcomes.receive())
        }

    @Test
    fun aTamperedSessionKemKeyOrCiphertextFailsTheHandshake() =
        runTest {
            val keyTampered = Rig(this, watchSide = editBody("hello", flip("q")))
            val keyCredentials = keyTampered.pair()
            keyTampered.outcomes.receive()
            assertEquals(LinkFailure.AUTHENTICATION, keyTampered.failedSession(keyCredentials))

            val cipherTampered = Rig(this, phoneSide = editBody("hello_reply", flip("e")))
            val cipherCredentials = cipherTampered.pair()
            cipherTampered.outcomes.receive()
            assertEquals(LinkFailure.AUTHENTICATION, cipherTampered.failedSession(cipherCredentials))
        }
}
