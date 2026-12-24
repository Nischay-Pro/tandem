package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield

class PairingWindowTest {
    private suspend fun settle() = repeat(SETTLE_ROUNDS) { yield() }

    private fun TestScope.attempt(
        window: PairingWindow,
        name: String,
        holders: MutableList<String>,
    ): Job =
        launch {
            var held = false
            try {
                held = window.begin(coroutineContext.job)
                holders += name
                awaitCancellation()
            } finally {
                if (held) window.attempt.unlock()
            }
        }

    @Test
    fun anAttemptWithAnAnswerIsNotReplacedAndOnlyTheNewestClaims() =
        runTest {
            val window = PairingWindow { null }
            val first = Job()
            assertTrue(window.begin(first))

            assertFalse(window.claim(first))
            assertTrue(window.answered(first))
            assertFalse(window.begin(Job()))
            assertTrue(window.claim(first))
            assertEquals(PairingStatus.LINKING, window.status.value)
            assertFalse(window.begin(Job()))

            window.finish(first, null, LinkFailure.CLOSED)
            window.attempt.unlock()
            assertEquals(PairingStatus.WAITING, window.status.value)
            assertEquals(listOf(LinkFailure.CLOSED), window.failures.value)
        }

    @Test
    fun anUnansweredAttemptIsReplacedAndItsAnswerAndClaimAreDropped() =
        runTest {
            val window = PairingWindow { null }
            val old = Job()
            val newer = Job()
            assertTrue(window.begin(old))

            val second = async { window.begin(newer) }
            settle()
            assertTrue(old.isCancelled)
            window.finish(old, null, LinkFailure.CLOSED)
            window.attempt.unlock()

            assertTrue(second.await())
            assertFalse(window.answered(old))
            assertFalse(window.claim(old))
            assertEquals(listOf(LinkFailure.REJECTED), window.failures.value)
            assertTrue(window.answered(newer))
            assertTrue(window.claim(newer))
        }

    @Test
    fun aWindowThatClosedTakesNoAttempt() =
        runTest {
            val window = PairingWindow { null }
            window.close()

            assertFalse(window.begin(Job()))
        }

    @Test
    fun ofAttemptsArrivingAtOnceTheNewestWins() =
        runTest {
            val window = PairingWindow { null }
            val holders = mutableListOf<String>()
            val first = attempt(window, "first", holders)
            val second = attempt(window, "second", holders)
            val third = attempt(window, "third", holders)
            settle()

            assertEquals(listOf("first", "third"), holders)
            assertTrue(first.isCancelled)
            assertTrue(second.isCancelled)
            assertTrue(third.isActive)
            third.cancel()
        }

    @Test
    fun everyEndOpensTheWindowAgainAndThreeCountedOnesEndIt() =
        runTest {
            val window = PairingWindow { null }
            repeat(MAX_PAIRING_ATTEMPTS) {
                val job = Job()
                assertTrue(window.begin(job))
                window.answered(job)
                window.claim(job)
                window.finish(job, null, LinkFailure.PHONE_FAILED)
                window.attempt.unlock()
            }

            assertEquals(PairingStatus.TOO_MANY_ATTEMPTS, window.status.value)
        }

    @Test
    fun aWindowClosedDuringAnAttemptStaysClosedWhenItEnds() =
        runTest {
            val window = PairingWindow { null }
            val job = Job()
            window.begin(job)
            window.answered(job)
            window.claim(job)
            window.close()
            window.finish(job, null, LinkFailure.CLOSED)

            assertEquals(PairingStatus.CLOSED, window.status.value)
        }

    @Test
    fun tenSwitchesWithoutAnAnswerNeverUseUpTheTries() =
        runTest {
            val window = PairingWindow { null }
            val ends = listOf(LinkFailure.CLOSED, LinkFailure.TIMEOUT, LinkFailure.REJECTED)
            repeat(10) { n ->
                val job = Job()
                assertTrue(window.begin(job))
                window.finish(job, null, ends[n % ends.size])
                window.attempt.unlock()
                assertEquals(PairingStatus.WAITING, window.status.value)
            }

            val last = Job()
            assertTrue(window.begin(last))
            window.answered(last)
            assertTrue(window.claim(last))
            window.finish(last, "link", LinkFailure.CLOSED)

            assertEquals(PairingStatus.LINKED, window.status.value)
        }

    @Test
    fun anAnswerThatEndsWithoutALinkIsAGuess() =
        runTest {
            val window = PairingWindow { null }
            repeat(MAX_PAIRING_ATTEMPTS) {
                val job = Job()
                window.begin(job)
                window.answered(job)
                window.finish(job, null, LinkFailure.CLOSED)
                window.attempt.unlock()
            }

            assertEquals(PairingStatus.TOO_MANY_ATTEMPTS, window.status.value)
        }

    private companion object {
        const val SETTLE_ROUNDS = 10
    }
}
