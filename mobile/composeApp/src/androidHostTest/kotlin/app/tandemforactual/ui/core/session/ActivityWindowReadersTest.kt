package app.tandemforactual.ui.core.session

import android.os.Looper
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.BudgetSyncCheckpoint
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.core.ACTIVITY_TRANSACTION_PAGE_SIZE
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.session.activity.ActivityWindow
import app.tandemforactual.ui.core.session.activity.ActivityWindowRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** A sync reads the Activity list again in the background while the screen, on the main thread, is reading it. */
@RunWith(RobolectricTestRunner::class)
class ActivityWindowReadersTest {
    @Test
    fun aReaderInTheMiddleOfTheListKeepsTheWholeListWhenItIsReadAgain() =
        onWindow { window, sync ->
            val shown: List<*> = window.rows
            val held = window.rows.toList()
            val reader = shown.iterator()
            val first = reader.next()

            sync(records(2..ROWS))
            window.refresh(BUDGET)

            assertEquals(held, listOf(first) + reader.asSequence().toList())
            assertEquals(held.size - 1, window.rows.size)
        }

    /** The tests run on the main thread, so what a background read writes there waits until the looper runs. */
    @Test
    fun aReadInTheBackgroundChangesTheListOnlyOnTheMainThread() =
        onWindow { window, sync ->
            val held = window.rows.toList()
            val version = window.version
            val changes = window.changes
            sync(records(2..ROWS))

            val refresh = startRefresh(window)

            assertEquals(held, window.rows.toList())
            assertEquals(version, window.version)
            assertEquals(changes, window.changes)

            finish(refresh)
            assertEquals(held.drop(1), window.rows.toList())
            assertEquals(version + 1, window.version)
            assertEquals(changes + 1, window.changes)
        }

    @Test
    fun aReadStillWaitingForTheMainThreadIsDroppedWhenTheListIsForgotten() =
        onWindow { window, sync ->
            sync(records(2..ROWS))
            val refresh = startRefresh(window)

            window.reset()
            val version = window.version
            finish(refresh)

            assertTrue(window.rows.isEmpty())
            assertEquals(version, window.version)
        }

    @Test
    fun aReaderOfTheLoadedPagesKeepsTheWholeListWhenTheyAreReadAgain() =
        onWindow { _, sync ->
            activity.ensureActivityTransactionsLoaded(BUDGET)
            val shown: List<*> = activity.activityTransactionRecords
            val held = activity.activityTransactionRecords.toList()
            val reader = shown.iterator()
            val first = reader.next()

            sync(records(2..ROWS))
            activity.refreshActivityTransactionPages(BUDGET)

            assertEquals(held, listOf(first) + reader.asSequence().toList())
            assertEquals(held.size - 1, activity.activityTransactionRecords.size)
        }

    /** Starts a refresh as a sync does, and returns once it is done or waits for the main thread. */
    private suspend fun TandemMobileSession.startRefresh(window: ActivityWindow): Job {
        shadowOf(Looper.getMainLooper()).idle()
        val refresh = sessionScope.launch { window.refresh(BUDGET) }
        withTimeout(TIMEOUT_MS) { while (refresh.isActive && shadowOf(Looper.getMainLooper()).isIdle) delay(POLL_MS) }
        return refresh
    }

    private suspend fun finish(refresh: Job) =
        withTimeout(TIMEOUT_MS) {
            while (!refresh.isCompleted) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(POLL_MS)
            }
        }

    private fun onWindow(check: suspend TandemMobileSession.(ActivityWindow, suspend (List<RemoteBudgetRecord>) -> Unit) -> Unit): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, records(1..ROWS), "https://old.example.test")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val sync: suspend (List<RemoteBudgetRecord>) -> Unit = { changed ->
                    val expected = BudgetSyncCheckpoint("generation-1", "cursor-1")
                    repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-2", expected, changed)
                }
                val window = session.activity.window
                window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST))
                session.check(window, sync)
                session.stopWork()
            } finally {
                database.close()
            }
        }

    /** Newest first is the order of [numbers]. */
    private fun records(numbers: IntRange): List<RemoteBudgetRecord> =
        numbers.map { number ->
            val id = "t%03d".format(number)
            val date = "2026-%02d-%02d".format(12 - number / 28, 28 - number % 28)
            val body = """{"id":"$id","amount":-6348,"account":"checking","date":${date.replace("-", "")}}"""
            cachedRecord("transaction", id, "revision-1", body)
                .copy(recordDate = date, accountId = "checking", amountMinor = -6348L)
        }

    private companion object {
        const val BUDGET = "budget-1"
        const val ROWS = ACTIVITY_TRANSACTION_PAGE_SIZE / 2
        const val TIMEOUT_MS = 20_000L
        const val POLL_MS = 10L
    }
}
