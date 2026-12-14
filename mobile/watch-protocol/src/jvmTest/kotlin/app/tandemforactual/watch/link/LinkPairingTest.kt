package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class LinkPairingTest {
    private suspend fun Rig.failedPairing(confirm: Boolean = true): LinkFailure =
        assertFailsWith<LinkException> { client.pair { confirm } }.failure

    @Test
    fun bothSidesShowTheSameCodeAndKeepTheSameKey() =
        runTest {
            val rig = Rig(this)
            var phoneCode = ""
            var watchCode = ""
            val window =
                rig.server.openPairing {
                    phoneCode = it
                    true
                }
            val credentials =
                rig.client.pair {
                    watchCode = it
                    true
                }

            assertEquals(6, watchCode.length)
            assertEquals(phoneCode, watchCode)
            assertContentEquals(credentials.key, rig.keys.stored.getValue(credentials.linkId))
            assertEquals(KEY_BYTES, credentials.key.size)
            assertEquals(PairingStatus.LINKED, window.status.value)
            assertNull(rig.outcomes.receive())
            window.close()
            assertEquals(PairingStatus.LINKED, window.status.value)
        }

    @Test
    fun aKeySwappedInTheMiddleChangesTheCodeAndFailsTheConfirmation() =
        runTest {
            val attacker = testKeyPair(ByteArray(32) { if (it == 0) 1 else 0x55 })
            val rig = Rig(this, phoneSide = editBody("pair_key", replace("k", attacker.publicKey)))
            var phoneCode = ""
            var watchCode = ""
            val window =
                rig.server.openPairing {
                    phoneCode = it
                    true
                }

            val failure =
                assertFailsWith<LinkException> {
                    rig.client.pair {
                        watchCode = it
                        true
                    }
                }.failure

            assertNotEquals(phoneCode, watchCode)
            assertEquals(LinkFailure.AUTHENTICATION, failure)
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertTrue(rig.keys.stored.isEmpty())
            assertEquals(PairingStatus.WAITING, window.status.value)
        }

    @Test
    fun aRevealThatDoesNotMatchTheCommitmentIsRefused() =
        runTest {
            val rig = Rig(this, watchSide = editBody("pair_reveal", flip("n")))
            val approvals = mutableListOf<String>()
            rig.server.openPairing {
                approvals += it
                true
            }

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            assertTrue(approvals.isEmpty())
        }

    @Test
    fun threeFailedAttemptsCloseTheWindow() =
        runTest {
            val rig = Rig(this)
            val window = rig.server.openPairing { true }

            repeat(MAX_PAIRING_ATTEMPTS) {
                assertEquals(PairingStatus.WAITING, window.status.value)
                assertEquals(LinkFailure.REJECTED, rig.failedPairing(confirm = false))
                assertEquals(LinkFailure.CLOSED, rig.outcomes.receive())
            }

            assertEquals(PairingStatus.TOO_MANY_ATTEMPTS, window.status.value)
            assertEquals(LinkFailure.BUSY, rig.failedPairing())
            assertEquals(LinkFailure.BUSY, rig.outcomes.receive())
        }

    @Test
    fun theUserOnThePhoneCanSayTheCodesDiffer() =
        runTest {
            val rig = Rig(this)
            rig.server.openPairing { false }

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.REJECTED, rig.outcomes.receive())
        }

    @Test
    fun pairingNeedsAnOpenWindowAndOneWatchAtATime() =
        runTest {
            val rig = Rig(this)
            assertEquals(LinkFailure.BUSY, rig.failedPairing())

            rig.server.openPairing { true }.close()
            assertEquals(LinkFailure.BUSY, rig.failedPairing())

            val approved = CompletableDeferred<Boolean>()
            rig.server.openPairing { approved.await() }
            val first = async { rig.client.pair { true } }
            delay(1)
            assertEquals(LinkFailure.BUSY, rig.failedPairing())
            approved.complete(true)
            assertEquals(KEY_BYTES, first.await().key.size)
        }

    @Test
    fun aWatchNewerThanThePhoneIsToldToUpdateThePhone() =
        runTest {
            val rig = Rig(this, watchVersions = VersionRange(2, 2))
            rig.server.openPairing { true }

            assertEquals(LinkFailure.UPDATE_PHONE, rig.failedPairing())
            assertEquals(LinkFailure.UPDATE_PHONE, rig.outcomes.receive())
        }

    @Test
    fun aPhoneOfferingAVersionTheWatchNeverSentIsMalformed() =
        runTest {
            val rig = Rig(this, phoneSide = editBody("pair_key") { JsonObject(it + ("v" to JsonPrimitive(9))) })
            rig.server.openPairing { true }

            assertEquals(LinkFailure.MALFORMED, rig.failedPairing())
        }

    @Test
    fun anUnansweredCodeTimesOutOnBothSides() =
        runTest {
            val rig = Rig(this)
            rig.server.openPairing { awaitCancellation() }

            assertEquals(LinkFailure.TIMEOUT, failureAfter(PAIRING_CONFIRM_TIMEOUT_MS) { rig.client.pair { true } })
            assertEquals(LinkFailure.TIMEOUT, rig.outcomes.receive())
        }

    @Test
    fun everyAttemptThatDoesNotLinkCounts() =
        runTest {
            val rig = Rig(this)
            var approvals = 0
            val window =
                rig.server.openPairing {
                    approvals++
                    check(approvals > 1) { "screen gone" }
                    true
                }

            assertEquals(LinkFailure.CLOSED, rig.failedPairing())
            assertEquals(LinkFailure.PHONE_FAILED, rig.outcomes.receive())
            rig.keys.failure = IllegalStateException("keystore full")
            rig.client.pair { true }
            assertEquals(LinkFailure.PHONE_FAILED, rig.outcomes.receive())
            rig.keys.failure = java.io.IOException("keystore locked")
            rig.client.pair { true }
            assertEquals(LinkFailure.CLOSED, rig.outcomes.receive())

            assertEquals(PairingStatus.TOO_MANY_ATTEMPTS, window.status.value)
        }

    @Test
    fun closingTheWindowDuringAnAttemptWins() =
        runTest {
            val rig = Rig(this)
            val approved = CompletableDeferred<Boolean>()
            val window = rig.server.openPairing { approved.await() }
            val attempt = async { assertFailsWith<LinkException> { rig.client.pair { true } }.failure }
            delay(1)
            window.close()
            approved.complete(true)

            assertEquals(LinkFailure.CLOSED, attempt.await())
            assertEquals(LinkFailure.REJECTED, rig.outcomes.receive())
            assertEquals(PairingStatus.CLOSED, window.status.value)
            assertTrue(rig.keys.stored.isEmpty())
        }

    @Test
    fun aWindowClosedDuringTheLastConfirmationStoresNothing() =
        runTest {
            val rig = Rig(this)
            val watchConfirmed = CompletableDeferred<Boolean>()
            val window = rig.server.openPairing { true }
            val attempt = async { rig.client.pair { watchConfirmed.await() } }
            delay(1)
            window.close()
            watchConfirmed.complete(true)

            assertEquals(KEY_BYTES, attempt.await().key.size)
            assertEquals(LinkFailure.REJECTED, rig.outcomes.receive())
            assertTrue(rig.keys.stored.isEmpty())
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
            rig.server.openPairing { true }

            assertEquals(LinkFailure.AUTHENTICATION, rig.failedPairing())
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
        }
}
