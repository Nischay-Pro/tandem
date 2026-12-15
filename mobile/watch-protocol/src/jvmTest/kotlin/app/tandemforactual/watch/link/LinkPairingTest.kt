package app.tandemforactual.watch.link

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class LinkPairingTest {
    private suspend fun Rig.failedPairing(): LinkFailure = assertFailsWith<LinkException> { pairWatch() }.failure

    @Test
    fun aWatchConfirmationThatDoesNotVerifyStoresNothing() =
        runTest {
            val rig = Rig(this, watchSide = editBody("pair_confirm", flip("m")))
            val window = rig.openPairing()

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertTrue(rig.keys.stored.isEmpty())
            assertEquals(PairingStatus.WAITING, window.status.value)
        }

    @Test
    fun onlyALinkThatWentThroughIsAnnounced() =
        runTest {
            val rig = Rig(this, watchSide = editBody("pair_confirm", flip("m")))
            rig.openPairing()
            rig.failedPairing()
            rig.outcomes.receive()
            assertTrue(rig.handler.paired.isEmpty())

            val linked = Rig(this)
            val credentials = linked.pair()
            assertNull(linked.outcomes.receive())
            assertEquals(listOf(credentials.linkId), linked.handler.paired)
        }

    @Test
    fun aStoredLinkIsAnnouncedEvenWhenItsConfirmationCannotBeSent() =
        runTest {
            val rig = Rig(this, phoneSide = editBody("pair_confirm") { throw IOException("dropped") })
            val window = rig.openPairing()

            assertFailsWith<LinkException> { rig.pairWatch() }
            assertEquals(LinkFailure.CLOSED, rig.outcomes.receive())

            assertEquals(PairingStatus.LINKED, window.status.value)
            assertEquals(
                rig.keys.stored.keys
                    .toList(),
                rig.handler.paired,
            )
            assertEquals(1, rig.handler.paired.size)
        }

    @Test
    fun aPhoneConfirmationThatDoesNotVerifyFailsOnTheWatch() =
        runTest {
            val rig = Rig(this, phoneSide = editBody("pair_confirm", flip("m")))
            rig.openPairing()

            assertEquals(LinkFailure.AUTHENTICATION, rig.failedPairing())
            assertNull(rig.outcomes.receive())
        }

    @Test
    fun aRevealThatDoesNotMatchTheCommitmentIsRefused() =
        runTest {
            val rig = Rig(this, watchSide = editBody("pair_reveal", flip("n")))
            rig.openPairing()

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertTrue(rig.relay.methods.isEmpty())
        }

    @Test
    fun aUserWhoGivesUpUsesAnAttemptAndThreeCloseTheWindow() =
        runTest {
            val rig = Rig(this)
            val answers = mutableListOf<String?>(null, "")
            val window = rig.server.openPairing { answers.removeFirstOrNull() }

            repeat(MAX_PAIRING_ATTEMPTS) {
                assertEquals(PairingStatus.WAITING, window.status.value)
                assertEquals(LinkFailure.CLOSED, rig.failedPairing())
                assertEquals(LinkFailure.REJECTED, rig.outcomes.receive())
            }

            assertEquals(PairingStatus.TOO_MANY_ATTEMPTS, window.status.value)
            assertEquals(LinkFailure.BUSY, rig.failedPairing())
            assertEquals(LinkFailure.BUSY, rig.outcomes.receive())
        }

    @Test
    fun pairingNeedsAnOpenWindowAndOneWatchAtATime() =
        runTest {
            val rig = Rig(this)
            assertEquals(LinkFailure.BUSY, rig.failedPairing())

            rig.openPairing().close()
            assertEquals(LinkFailure.BUSY, rig.failedPairing())

            val scanned = CompletableDeferred<Unit>()
            rig.server.openPairing {
                scanned.await()
                rig.relay.proof(it)
            }
            val first = async { rig.pairWatch() }
            delay(1)
            assertEquals(LinkFailure.BUSY, rig.failedPairing())
            scanned.complete(Unit)
            assertEquals(KEY_BYTES, first.await().key.size)
        }

    @Test
    fun aWatchThatHangsUpWhileTheUserIsAskedFreesTheWindowForItsNextAttempt() =
        runTest {
            PairingMethod.entries.forEach { method ->
                val rig = Rig(this)
                val asked = CompletableDeferred<Unit>()
                var prompts = 0
                val window =
                    rig.server.openPairing {
                        if (++prompts > 1) return@openPairing rig.relay.proof(it)
                        asked.complete(Unit)
                        awaitCancellation()
                    }
                val stale = async { rig.client.pair(method) {} }
                asked.await()
                stale.cancel()

                assertEquals(LinkFailure.CLOSED, rig.outcomes.receive())
                assertEquals(PairingStatus.WAITING, window.status.value)
                assertEquals(KEY_BYTES, rig.pairWatch(method).key.size)
                assertEquals(listOf(LinkFailure.CLOSED), window.failures.value)
                assertEquals(PairingStatus.LINKED, window.status.value)
            }
        }

    @Test
    fun aWatchNewerThanThePhoneIsToldToUpdateThePhone() =
        runTest {
            val rig = Rig(this, watchVersions = VersionRange(2, 2))
            rig.openPairing()

            assertEquals(LinkFailure.UPDATE_PHONE, rig.failedPairing())
            assertEquals(LinkFailure.UPDATE_PHONE, rig.outcomes.receive())
        }

    @Test
    fun aPhoneOfferingAVersionTheWatchNeverSentIsMalformed() =
        runTest {
            val rig = Rig(this, phoneSide = editBody("pair_key") { JsonObject(it + ("v" to JsonPrimitive(9))) })
            rig.openPairing()

            assertEquals(LinkFailure.MALFORMED, rig.failedPairing())
        }

    @Test
    fun anUnansweredPromptTimesOutOnThePhone() =
        runTest {
            val rig = Rig(this)
            rig.server.openPairing { awaitCancellation() }

            assertEquals(LinkFailure.CLOSED, failureAfter(PAIRING_PROOF_TIMEOUT_MS) { rig.pairWatch() })
            assertEquals(LinkFailure.TIMEOUT, rig.outcomes.receive())
        }

    @Test
    fun aPhoneThatNeverConfirmsTimesOutOnTheWatch() =
        runTest {
            val rig = Rig(this)
            rig.keys.storing = CompletableDeferred()
            rig.openPairing()

            assertEquals(LinkFailure.TIMEOUT, failureAfter(PAIRING_ANSWER_TIMEOUT_MS) { rig.pairWatch() })
        }

    @Test
    fun everyAttemptThatDoesNotLinkCountsAndAFailedStoreSendsNoConfirmation() =
        runTest {
            val rig = Rig(this)
            var prompts = 0
            val window =
                rig.server.openPairing { method ->
                    rig.relay.proof(method).also { check(++prompts > 1) { "screen gone" } }
                }

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.PHONE_FAILED, rig.outcomes.receive())
            rig.keys.failure = IllegalStateException("keystore full")
            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.PHONE_FAILED, rig.outcomes.receive())
            rig.keys.failure = IOException("keystore locked")
            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.CLOSED, rig.outcomes.receive())

            assertEquals(PairingStatus.TOO_MANY_ATTEMPTS, window.status.value)
            assertEquals(listOf(LinkFailure.PHONE_FAILED, LinkFailure.PHONE_FAILED, LinkFailure.CLOSED), window.failures.value)
            assertTrue(rig.keys.stored.isEmpty())
        }

    @Test
    fun anAttemptCancelledOnThePhoneCountsAsClosed() =
        runTest {
            val rig = Rig(this)
            val window = rig.server.openPairing { throw CancellationException("screen gone") }

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())

            assertEquals(listOf(LinkFailure.CLOSED), window.failures.value)
            assertEquals(PairingStatus.WAITING, window.status.value)
        }

    @Test
    fun closingTheWindowBeforeTheKeyIsStoredWins() =
        runTest {
            val rig = Rig(this)
            val scanned = CompletableDeferred<Unit>()
            val window =
                rig.server.openPairing {
                    scanned.await()
                    rig.relay.proof(it)
                }
            val attempt = async { rig.failedPairing() }
            delay(1)
            window.close()
            scanned.complete(Unit)

            assertEquals(LinkFailure.CLOSED, attempt.await())
            assertEquals(LinkFailure.REJECTED, rig.outcomes.receive())
            assertEquals(PairingStatus.CLOSED, window.status.value)
            assertTrue(rig.keys.stored.isEmpty())
        }

    @Test
    fun aCloseWhileTheKeyIsStoredStillLinks() =
        runTest {
            val rig = Rig(this)
            val stored = CompletableDeferred<Unit>()
            rig.keys.storing = stored
            val window = rig.openPairing()
            val attempt = async { rig.pairWatch() }
            delay(1)
            assertEquals(PairingStatus.LINKING, window.status.value)
            window.close()
            stored.complete(Unit)

            val credentials = attempt.await()
            assertContentEquals(credentials.key, rig.keys.stored.getValue(credentials.linkId))
            assertEquals(PairingStatus.LINKED, window.status.value)
        }

    @Test
    fun aCloseWhileAStoreFailsLeavesTheWindowClosed() =
        runTest {
            val rig = Rig(this)
            val stored = CompletableDeferred<Unit>()
            rig.keys.storing = stored
            rig.keys.failure = IllegalStateException("keystore full")
            val window = rig.openPairing()
            val attempt = async { rig.failedPairing() }
            delay(1)
            window.close()
            stored.complete(Unit)

            assertEquals(LinkFailure.CLOSED, attempt.await())
            assertEquals(LinkFailure.PHONE_FAILED, rig.outcomes.receive())
            assertEquals(PairingStatus.CLOSED, window.status.value)
        }

    @Test
    fun aNarrowedVersionOfferFailsTheConfirmation() =
        runTest {
            val wide = VersionRange(1, 2)
            val rig =
                Rig(
                    this,
                    phoneVersions = wide,
                    watchVersions = wide,
                    watchSide = editBody("pair_hello") { JsonObject(it + ("v" to JsonArray(listOf(JsonPrimitive(1), JsonPrimitive(1))))) },
                )
            rig.openPairing()

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
        }
}
