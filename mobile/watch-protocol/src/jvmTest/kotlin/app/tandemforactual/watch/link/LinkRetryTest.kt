package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

class LinkRetryTest {
    @Test
    fun aNewAttemptReplacesAnOldOneThatIsStillOpen() =
        runTest {
            val rig = Rig(this)
            val code = CompletableDeferred<String>()
            val asked = mutableListOf<PairingMethod>()
            val window =
                rig.server.openPairing { method ->
                    asked += method
                    if (method == PairingMethod.QR_CODE) awaitCancellation() else code.await()
                }
            val stale = async { assertFailsWith<LinkException> { rig.pairWatch(PairingMethod.QR_CODE) } }
            while (asked.isEmpty()) delay(1)

            val fresh = async { rig.pairWatch(PairingMethod.TYPED_CODE) }
            while (rig.relay.seen.size < 2) delay(1)
            code.complete(rig.relay.seen.last())

            assertEquals(KEY_BYTES, fresh.await().key.size)
            assertEquals(LinkFailure.CLOSED, stale.await().failure)
            assertEquals(listOf(PairingMethod.QR_CODE, PairingMethod.TYPED_CODE), asked)
            assertEquals(1, rig.keys.stored.size)
            assertEquals(listOf(LinkFailure.REJECTED), window.failures.value)
        }

    @Test
    fun aWatchThatLeavesBeforeItIsAnsweredIsNotAFailureAndTheNextOneStartsAtOnce() =
        runTest {
            val rig = Rig(this)
            var prompts = 0
            val window =
                rig.server.openPairing {
                    if (++prompts == 1) awaitCancellation()
                    while (rig.relay.seen.size < 2) delay(1)
                    rig.relay.seen.last()
                }
            val left = async { rig.client.pair(PairingMethod.TYPED_CODE, rig.relay::show) }
            while (prompts == 0) delay(1)
            left.cancel()
            delay(1)

            assertEquals(KEY_BYTES, rig.pairWatch(PairingMethod.TYPED_CODE).key.size)
            assertEquals(listOf(LinkFailure.REJECTED), window.failures.value)
        }

    @Test
    fun anAttemptStoringItsKeyIsNotReplacedAndStillLinks() =
        runTest {
            val rig = Rig(this)
            rig.keys.storing = CompletableDeferred()
            val window = rig.openPairing()
            val first = async { rig.pairWatch() }
            while (window.status.value != PairingStatus.LINKING) delay(1)

            assertEquals(LinkFailure.BUSY, assertFailsWith<LinkException> { rig.pairWatch() }.failure)
            rig.keys.storing?.complete(Unit)

            assertEquals(KEY_BYTES, first.await().key.size)
            assertEquals(PairingStatus.LINKED, window.status.value)
            assertEquals(1, rig.keys.stored.size)
        }

    @Test
    fun anAnswerInTheLastMomentLinksAndOneAfterItDoesNot() =
        runTest {
            val inTime = Rig(this)
            inTime.server.openPairing {
                delay(PAIRING_ANSWER_TIMEOUT_MS - 100)
                inTime.relay.proof(it)
            }
            assertEquals(KEY_BYTES, inTime.pairWatch().key.size)

            val late = Rig(this)
            val window =
                late.server.openPairing {
                    delay(PAIRING_ANSWER_TIMEOUT_MS + 100)
                    late.relay.proof(it)
                }
            assertEquals(LinkFailure.TIMEOUT, failureAfter(PAIRING_PROOF_TIMEOUT_MS) { late.pairWatch() })

            delay(1)
            assertTrue(late.keys.stored.isEmpty())
            assertEquals(PairingStatus.WAITING, window.status.value)
        }

    @Test
    fun theRightCodeLinksRightAfterAWrongOne() =
        runTest {
            val rig = Rig(this)
            val window = rig.openPairing()
            rig.relay.edit = { "0123ABCD" }
            assertFailsWith<LinkException> { rig.pairWatch(PairingMethod.TYPED_CODE) }
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
            rig.relay.edit = { it }

            assertEquals(KEY_BYTES, rig.pairWatch(PairingMethod.TYPED_CODE).key.size)
            assertEquals(PairingStatus.LINKED, window.status.value)
            assertTrue(rig.keys.stored.isNotEmpty())
        }
}
