package app.tandemforactual.android.watch

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ServiceDecisionsTest {
    @Test
    fun aStopDecidedOnStaleFactsLandsBeforeALaterStart() =
        runTest {
            val decisions = ServiceDecisions(StandardTestDispatcher(testScheduler))
            val actions = mutableListOf<String>()
            val stopping = CompletableDeferred<Unit>()
            var linked = false

            decisions.decide(GRACE_MS) {
                val seen = linked
                stopping.await()
                if (!seen) actions += "stop"
            }
            testScheduler.advanceTimeBy(GRACE_MS + 1)
            runCurrent()
            linked = true
            decisions.decide { if (linked) actions += "start" }
            runCurrent()
            assertEquals(emptyList<String>(), actions)

            stopping.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("stop", "start"), actions)
        }

    @Test
    fun cancellingDropsWaitingDecisionsAndLaterOnesStillRun() =
        runTest {
            val decisions = ServiceDecisions(StandardTestDispatcher(testScheduler))
            val actions = mutableListOf<String>()

            decisions.decide(GRACE_MS) { actions += "stop" }
            decisions.cancelPending()
            decisions.decide { actions += "start" }
            advanceUntilIdle()

            assertEquals(listOf("start"), actions)
        }
}

private const val GRACE_MS = 2_000L
