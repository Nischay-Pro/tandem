package app.tandemforactual.ui.core.state

import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.MonthStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.withContext

class AppCountingHolderTest {
    private val scheduler = TestCoroutineScheduler()
    private val scope = CoroutineScope(StandardTestDispatcher(scheduler))
    private val records = CountingRecordSet(emptyList(), emptyList(), emptyList(), listOf(record("account", "checking", json = "{}")))

    private fun inputs(
        amount: Long,
        today: String = "2026-12-20",
    ) = CountingInputs(
        "home",
        listOf(SearchableBudgetTransaction("t", "2026-12-05", "checking", null, null, amount, null, null, null, null, null, false)),
        records,
        emptyMap(),
        "USD",
        emptyList(),
        MonthStart(1, previousWorkingDay = false),
        today,
    )

    private fun AppCountingHolder.checking() = valueFor("home", "USD")?.todayBalances?.byAccount?.get("checking")

    @Test
    fun aBuildThatFinishesAfterClearNeverLandsEvenWhenItIgnoresCancellation() {
        val gate = CompletableDeferred<Unit>()
        val holder =
            AppCountingHolder(scope) { next ->
                if (next.today == "2026-12-01") withContext(NonCancellable) { gate.await() }
                next.build()
            }
        holder.load(inputs(-4_000, today = "2026-12-01"))
        scheduler.runCurrent()
        holder.clear()
        holder.load(inputs(-500))
        scheduler.runCurrent()
        gate.complete(Unit)
        scheduler.advanceUntilIdle()

        assertEquals(-500, holder.checking())
    }

    @Test
    fun theNewestInputIsBuiltAgainWhenItWasLoadedBeforeAClearAndLoadedAgainAfterIt() {
        var builds = 0
        val holder =
            AppCountingHolder(scope) { next ->
                builds++
                next.build()
            }
        val newest = inputs(-4_000)
        holder.load(newest)
        holder.clear()
        holder.load(newest)
        scheduler.advanceUntilIdle()

        assertEquals(-4_000, holder.checking())
        assertTrue(builds in 1..2, "$builds builds")
        holder.clear()
        holder.load(newest)
        scheduler.advanceUntilIdle()
        assertEquals(-4_000, holder.checking())
    }

    @Test
    fun messagesFromManyCallersAreTakenOneAfterTheOtherInTheOrderTheyCame() {
        val holder = AppCountingHolder(scope)
        holder.load(inputs(-1_000))
        holder.clear()
        holder.load(inputs(-2_000))
        holder.load(inputs(-3_000))
        holder.clear()
        holder.load(inputs(-4_000))
        scheduler.advanceUntilIdle()

        assertEquals(-4_000, holder.checking())
    }

    @Test
    fun aFailedBuildIsTriedAgainOnlyForNewInputsOrWhenAsked() {
        var builds = 0
        val holder =
            AppCountingHolder(scope) { next ->
                builds++
                if (next.today == "2026-12-20") error("no counting")
                next.build()
            }
        val failing = inputs(-4_000)
        repeat(5) {
            holder.load(failing)
            scheduler.advanceUntilIdle()
        }

        assertEquals(1, builds)
        assertNotNull(holder.failure)
        holder.retry()
        scheduler.advanceUntilIdle()
        assertEquals(2, builds)
        holder.load(inputs(-4_000, today = "2026-12-21"))
        scheduler.advanceUntilIdle()
        assertEquals(3, builds)
        assertNull(holder.failure)
        assertEquals(-4_000, holder.checking())
    }

    @Test
    fun clearCancelsTheRunningBuildAtOnce() {
        var cancelled = false
        val holder =
            AppCountingHolder(scope) {
                try {
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }
        holder.load(inputs(-4_000))
        scheduler.runCurrent()
        assertTrue(!cancelled)
        holder.clear()
        scheduler.runCurrent()

        assertTrue(cancelled)
        assertNull(holder.checking())
    }

    @Test
    fun aBuildForARepositoryNoLongerInUseLeavesNoValueNoErrorAndNoRetry() {
        var builds = 0
        val holder =
            AppCountingHolder(scope) {
                builds++
                null
            }
        val outdated = inputs(-4_000)
        repeat(3) {
            holder.load(outdated)
            scheduler.advanceUntilIdle()
        }

        assertEquals(1, builds)
        assertNull(holder.checking())
        assertNull(holder.failure)
    }

    @Test
    fun aRealErrorIsShownAndTheLastCountingStays() {
        val holder =
            AppCountingHolder(scope) { next ->
                if (next.today == "2026-12-21") throw IllegalStateException("database is damaged") else next.build()
            }
        holder.load(inputs(-4_000))
        scheduler.advanceUntilIdle()
        val built = holder.valueFor("home", "USD")
        holder.load(inputs(-500, today = "2026-12-21"))
        scheduler.advanceUntilIdle()

        assertEquals("database is damaged", holder.failure?.message)
        assertSame(built, holder.valueFor("home", "USD"))
    }

    @Test
    fun clearTellsReadersEvenWhenNothingWasShownSoTheyLoadAgain() {
        val gate = CompletableDeferred<Unit>()
        val holder =
            AppCountingHolder(scope) { next ->
                gate.await()
                next.build()
            }
        holder.load(inputs(-4_000))
        scheduler.runCurrent()
        assertNull(holder.checking())
        Snapshot.sendApplyNotifications()
        var told = 0
        val observer = Snapshot.registerApplyObserver { _, _ -> told++ }
        try {
            holder.clear()
            Snapshot.sendApplyNotifications()
        } finally {
            observer.dispose()
        }

        assertTrue(told > 0, "a reader that saw nothing before the clear was not told about it")
    }

    @Test
    fun theInputsLoadedAfterAClearWhileABuildRanShowWithoutAnotherLoad() {
        val gate = CompletableDeferred<Unit>()
        val holder =
            AppCountingHolder(scope) { next ->
                if (next.today == "2026-12-01") withContext(NonCancellable) { gate.await() }
                next.build()
            }
        holder.load(inputs(-4_000, today = "2026-12-01"))
        scheduler.runCurrent()
        assertNull(holder.checking())
        holder.clear()
        holder.load(inputs(-500))
        scheduler.runCurrent()
        assertEquals(-500, holder.checking())
        gate.complete(Unit)
        scheduler.advanceUntilIdle()

        assertEquals(-500, holder.checking())
    }

    @Test
    fun aClearWithNothingLoadedAfterwardsStartsNoBuildAndShowsNothing() {
        var builds = 0
        val holder =
            AppCountingHolder(scope) { next ->
                builds++
                next.build()
            }
        holder.load(inputs(-4_000))
        scheduler.advanceUntilIdle()
        assertEquals(-4_000, holder.checking())
        holder.clear()
        scheduler.advanceUntilIdle()

        assertEquals(1, builds)
        assertNull(holder.checking())
        assertNull(holder.failure)
    }

    @Test
    fun aBuildCancelledFromOutsideAnUnexpectedErrorAndAClosedPoolEachLeaveRoomForNewInputs() {
        val handler = CoroutineExceptionHandler { _, _ -> }
        val supervised = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scheduler) + handler)
        val ends =
            ArrayDeque(
                listOf<() -> Nothing>({
                    throw CancellationException("pool closed")
                }, { throw NotImplementedError("odd") }, { error("pool closed") }),
            )
        val holder =
            AppCountingHolder(supervised) { next ->
                if (next.today < "2026-12-04") ends.removeFirst()()
                next.build()
            }
        listOf("2026-12-01", "2026-12-02", "2026-12-03").forEach { day ->
            holder.load(inputs(-1_000, today = day))
            scheduler.advanceUntilIdle()
            assertNull(holder.checking())
            assertNotNull(holder.failure)
        }
        holder.load(inputs(-4_000))
        scheduler.advanceUntilIdle()

        assertEquals(-4_000, holder.checking())
        assertNull(holder.failure)
    }

    @Test
    fun aHolderThatNeverCountsKeepsNoCoroutineAndTheFirstLoadStartsTheWorker() {
        val job = Job()
        val own = CoroutineScope(job + StandardTestDispatcher(scheduler))
        val holder = AppCountingHolder(own)
        holder.clear()
        holder.retry()
        scheduler.advanceUntilIdle()
        assertEquals(0, job.children.count())
        holder.load(inputs(-4_000))
        scheduler.advanceUntilIdle()
        assertEquals(1, job.children.count())
        assertEquals(-4_000, holder.checking())
    }
}
