package app.tandemforactual.watch.link

import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest

class LinkTypedCodeTest {
    private val otherCode = "0123ABCD"

    private suspend fun Rig.failedPairing(): LinkFailure = assertFailsWith<LinkException> { pairWatch(PairingMethod.TYPED_CODE) }.failure

    /** Plays the phone with [guess] as the code, never checks the watch, and confirms anyway; null skips J-PAKE. */
    private suspend fun fakePhone(
        connection: LinkConnection,
        guess: suspend () -> String?,
    ) {
        val channel = PlainChannel(connection)
        val environment = PairingEnvironment(FixedEntropy(nextSeed()), EmptyCoroutineContext)
        val hello = channel.expect { it as? PairHello }
        val keyPair = environment.entropy.newKeyPair()
        val kem = encapsulate(hello.kemKey, environment.entropy)
        val offer =
            PairKey(LINK_VERSION, keyPair.publicKey, environment.entropy.nextBytes(NONCE_BYTES), "ab".repeat(LINK_ID_BYTES), kem.ciphertext)
        channel.send(offer)
        val reveal = channel.expect { it as? PairReveal }
        val proof =
            guess()?.let { code ->
                val first = channel.expect { it as? PakeRound1 }
                val pake = Pake(PAKE_PHONE_ID, PAKE_WATCH_ID, code, environment)
                channel.send(pake.round1())
                channel.send(pake.round2(first))
                pake.key(channel.expect { it as? PakeRound2 })
            } ?: ByteArray(0)
        val exchanged = sharedSecret(keyPair, reveal.key) + kem.secret
        val secrets = pairingSecrets(exchanged, hello, offer, PairingShare(reveal.key, reveal.nonce), proof)
        channel.send(PairConfirm(secrets.confirmation(PHONE_CONFIRM_LABEL)))
    }

    @Test
    fun aPhoneThatDoesNotKnowTheCodeCannotTakeTheWatch() =
        runTest {
            val loopback = LoopbackTransport()
            val watch = LinkClient(loopback, FixedEntropy(nextSeed()), currentLinkVersions, EmptyCoroutineContext)

            suspend fun pairedWith(guess: suspend (CompletableDeferred<String>) -> String?): LinkCredentials {
                val shown = CompletableDeferred<String>()
                val phone = async { fakePhone(loopback.incoming.receive()) { guess(shown) } }
                return watch.pair(PairingMethod.TYPED_CODE) { shown.complete(it) }.also { phone.await() }
            }

            assertEquals(LinkFailure.MALFORMED, assertFailsWith<LinkException> { pairedWith { null } }.failure)
            assertEquals(LinkFailure.AUTHENTICATION, assertFailsWith<LinkException> { pairedWith { otherCode } }.failure)
            assertEquals(KEY_BYTES, pairedWith { it.await() }.key.size)
        }

    @Test
    fun aWatchThatDoesNotKnowTheCodeIsRefused() =
        runTest {
            val rig = Rig(this)
            rig.relay.edit = { otherCode }
            rig.openPairing()

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertTrue(rig.keys.stored.isEmpty())
        }

    @Test
    fun aTypedCodeLinksHoweverItIsTyped() =
        runTest {
            val rig = Rig(this)
            rig.relay.edit = { "${it.take(4).lowercase()} - ${it.drop(4)}" }
            val window = rig.openPairing()

            val credentials = rig.pairWatch(PairingMethod.TYPED_CODE)

            assertTrue(isCode(rig.relay.seen.single()))
            assertEquals(listOf(PairingMethod.TYPED_CODE), rig.relay.methods)
            assertContentEquals(credentials.key, rig.keys.stored.getValue(credentials.linkId))
            assertEquals(PairingStatus.LINKED, window.status.value)
        }

    @Test
    fun somethingThatIsNotACodeIsRefusedBeforeTheExchange() =
        runTest {
            var phoneRounds = 0
            val rig = Rig(this, phoneSide = { frame -> frame.also { if (it.decodeToString().contains("\"pake_")) phoneRounds++ } })
            rig.relay.edit = { "12" }
            rig.openPairing()

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertEquals(0, phoneRounds)
        }

    @Test
    fun wrongCodesCountTowardTheLimit() =
        runTest {
            val rig = Rig(this)
            val typed = mutableListOf<(String) -> String>({ it.drop(1) + it.first() }, { "12" }, { "${it}0" })
            rig.relay.edit = { typed.removeFirst()(it) }
            val window = rig.openPairing()

            repeat(MAX_PAIRING_ATTEMPTS) {
                assertEquals(PairingStatus.WAITING, window.status.value)
                assertEquals(LinkFailure.CLOSED, rig.failedPairing())
                assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            }

            assertEquals(PairingStatus.TOO_MANY_ATTEMPTS, window.status.value)
            assertEquals(List(MAX_PAIRING_ATTEMPTS) { LinkFailure.AUTHENTICATION }, window.failures.value)
            assertEquals(LinkFailure.BUSY, rig.failedPairing())
            assertTrue(rig.keys.stored.isEmpty())
        }

    @Test
    fun aPhoneKeySwappedInTheMiddleFails() =
        runTest {
            val attacker = testKeyPair(ByteArray(32) { if (it == 0) 1 else 0x55 })
            val rig = Rig(this, phoneSide = editBody("pair_key", replace("k", attacker.publicKey)))
            rig.openPairing()

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertTrue(rig.keys.stored.isEmpty())
        }

    @Test
    fun aRoundThatFailsTheLibrarysChecksIsMalformed() =
        runTest {
            val identity = Rig(this, phoneSide = editBody("pake_1", replace("x2", byteArrayOf(1))))
            identity.openPairing()
            assertEquals(LinkFailure.MALFORMED, identity.failedPairing())

            val forged = Rig(this, watchSide = editBody("pake_2", flip("a")))
            forged.openPairing()
            assertEquals(LinkFailure.CLOSED, forged.failedPairing())
            assertEquals(LinkFailure.MALFORMED, forged.outcomes.receive())
        }

    @Test
    fun aReflectedFirstRoundFailsTheParticipantCheck() =
        runTest {
            var watchFirst = ByteArray(0)
            val rig =
                Rig(
                    this,
                    watchSide = { frame -> frame.also { if (it.decodeToString().contains("\"pake_1\"")) watchFirst = it } },
                    phoneSide = { frame -> if (frame.decodeToString().contains("\"pake_1\"")) watchFirst else frame },
                )
            rig.openPairing()

            assertEquals(LinkFailure.MALFORMED, rig.failedPairing())
        }
}
