package app.tandemforactual.ui.core.session

import android.os.Looper
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.ActivityScanOrder
import app.tandemforactual.data.store.ActivitySearchSpec
import app.tandemforactual.data.store.BudgetSyncCheckpoint
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.core.ACTIVITY_TRANSACTION_PAGE_SIZE
import app.tandemforactual.ui.core.ACTIVITY_WINDOW_MAX_ROWS
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.session.activity.ActivitySearchOrder
import app.tandemforactual.ui.core.session.activity.ActivityWindowRequest
import app.tandemforactual.ui.core.session.activity.WindowStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The Activity list reads its rows in windows of the database and keeps only the rows near the view. */
@RunWith(RobolectricTestRunner::class)
class ActivityWindowTest {
    @Test
    fun theWindowMovesDownAndUpTheListAndDropsRowsFarFromTheView() =
        onSession { session ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST))
            assertEquals(newest.take(ACTIVITY_TRANSACTION_PAGE_SIZE), ids(session))
            assertTrue(window.hasOlder)
            assertFalse(window.hasNewer)

            repeat(3) { window.loadOlder(BUDGET) }
            assertEquals(newest.subList(50, 50 + ACTIVITY_WINDOW_MAX_ROWS), ids(session))
            assertTrue(window.hasNewer)

            window.loadNewer(BUDGET)
            assertEquals(newest.subList(0, ACTIVITY_WINDOW_MAX_ROWS), ids(session))
            assertTrue(window.hasOlder)
            assertFalse(window.hasNewer)
        }

    @Test
    fun tryingAgainRepeatsTheMoveThatLastRan() =
        onSession { session ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST))
            window.loadOlder(BUDGET)
            window.retry(BUDGET)
            assertEquals(newest.take(ACTIVITY_TRANSACTION_PAGE_SIZE * 3), ids(session))
            assertEquals(null, window.error)
        }

    @Test
    fun aWindowOpensOnADayOrOnATransactionWithRowsAroundIt() =
        onSession { session ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST), WindowStart.AtDate("2026-10-05"))
            val atDate = ids(session)
            assertEquals(newest.filter { it.date <= "2026-10-05" }.take(ACTIVITY_TRANSACTION_PAGE_SIZE), atDate)
            assertTrue(window.hasNewer)

            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.OLDEST_FIRST), WindowStart.AtRecord("t060"))
            val around = ids(session)
            val start = oldest.indexOfFirst { it.id == around.first().id }
            assertEquals(oldest.subList(start, start + around.size).map { it.id }, around.map { it.id })
            assertTrue("t060" in around.map { it.id })
            assertTrue(window.hasNewer && window.hasOlder)
        }

    @Test
    fun aRefreshRereadsTheHeldRowsWithoutChangingTheListWhenNothingChanged() =
        onSession { session ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST), WindowStart.AtRecord("t060"))
            val before = window.rows.toList()
            val version = window.version
            val changes = window.changes
            window.refresh(BUDGET)
            assertEquals(before, window.rows.toList())
            assertEquals(version, window.version)
            assertEquals(changes + 1, window.changes)
            assertEquals(before.first().recordId, window.rows.first().recordId)
            window.refresh("another")
            assertEquals(version, window.version)
        }

    @Test
    fun theListByPayeeNameKeepsEachGroupOfEqualNamesTogether() =
        onSession { session ->
            val window = session.activity.window
            val names = mapOf("p1" to "Müller", "p2" to "MÜLLER", "p3" to "Bäckerei")
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.PAYEE_A_TO_Z, null) { id -> names[id] ?: "No payee" })
            repeat(3) { window.loadOlder(BUDGET) }
            val shown = window.rows.map { names[it.payeeId] ?: "No payee" }
            val expected = shown.sortedWith { a, b -> a.compareTo(b, ignoreCase = true) }
            assertEquals(expected.map { it.lowercase() }, shown.map { it.lowercase() })
        }

    @Test
    fun resettingForgetsTheWindow() =
        onSession { session ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST))
            val generation = window.generation
            session.activity.reset()
            assertTrue(window.rows.isEmpty())
            assertEquals("", window.budgetId)
            assertTrue(window.generation > generation)
            window.loadOlder(BUDGET)
            assertTrue(window.rows.isEmpty())
        }

    @Test
    fun aListOfExactlyOnePageHasNothingOlder() =
        onSession(records(ACTIVITY_TRANSACTION_PAGE_SIZE)) { session, _ ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST))
            assertEquals(ACTIVITY_TRANSACTION_PAGE_SIZE, window.rows.size)
            assertFalse(window.hasOlder)
            assertFalse(window.hasNewer)
        }

    @Test
    fun aRefreshShowsTheFirstTransactionOfAnEmptyBudgetAndOneRestoredAfterTheLastWasDeleted() =
        onSession(emptyList()) { session, change ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST))
            assertTrue(window.rows.isEmpty())
            val only = records(1)
            change(only)
            window.refresh(BUDGET)
            assertEquals(listOf(idOf(1)), window.rows.map { it.recordId })
            change(emptyList())
            window.refresh(BUDGET)
            assertTrue(window.rows.isEmpty())
            change(only)
            window.refresh(BUDGET)
            assertEquals(listOf(idOf(1)), window.rows.map { it.recordId })
        }

    @Test
    fun aRefreshFollowsAnInsertADeleteADateEditAndAnUndo() =
        onSession(records(TRANSACTIONS)) { session, change ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST))
            val top = window.rows.first().recordId
            val all = records(TRANSACTIONS)

            change(all + dated("t900", "2027-01-02"))
            window.refresh(BUDGET)
            assertEquals("t900", window.rows.first().recordId)
            assertEquals(ACTIVITY_TRANSACTION_PAGE_SIZE, window.rows.size)

            change(all.filter { it.recordId != top })
            window.refresh(BUDGET)
            assertFalse(top in window.rows.map { it.recordId })

            change(all.map { if (it.recordId == top) dated(top, "2020-01-01") else it })
            window.refresh(BUDGET)
            assertFalse(top in window.rows.map { it.recordId })

            change(all)
            window.refresh(BUDGET)
            assertEquals(newest.take(ACTIVITY_TRANSACTION_PAGE_SIZE), ids(session))
        }

    @Test
    fun aSearchCountFollowsAMatchDeeperThanTheRowsOnScreen() =
        onSession(records(TRANSACTIONS)) { session, change ->
            val searchWindow = session.activity.searchWindow
            searchWindow.search(BUDGET, ActivitySearchSpec(), newestFirstOrder)
            until { searchWindow.matchCount != null }
            assertEquals(TRANSACTIONS.toLong(), searchWindow.matchCount)

            val deepest = records(TRANSACTIONS).first()
            change(records(TRANSACTIONS).filter { it.recordId != deepest.recordId })
            searchWindow.refresh(BUDGET)
            assertEquals(null, searchWindow.matchCount)
            until { searchWindow.matchCount != null }
            assertEquals(TRANSACTIONS - 1L, searchWindow.matchCount)
        }

    @Test
    fun searchRowsAlreadyReadStayAsTheyWereWhenTheNextPageArrives() =
        onSession(records(TRANSACTIONS)) { session, _ ->
            val searchWindow = session.activity.searchWindow
            searchWindow.search(BUDGET, ActivitySearchSpec(), newestFirstOrder)
            until { searchWindow.matchCount != null }
            val read = searchWindow.rows

            searchWindow.loadMore(BUDGET)
            until { searchWindow.rows.size > ACTIVITY_TRANSACTION_PAGE_SIZE }

            assertEquals(ACTIVITY_TRANSACTION_PAGE_SIZE, read.size)
        }

    /** The screen reads the rows on the main thread, so they may only change there. */
    @Test
    fun searchResultsArrivePublishedOnTheMainThread() =
        onSession(records(TRANSACTIONS)) { session, _ ->
            val searchWindow = session.activity.searchWindow
            searchWindow.search(BUDGET, ActivitySearchSpec(), newestFirstOrder)

            delay(UNPUBLISHED_MS)
            assertTrue(searchWindow.rows.isEmpty(), "rows changed while the main thread was busy")

            until { searchWindow.matchCount != null }
            assertEquals(ACTIVITY_TRANSACTION_PAGE_SIZE, searchWindow.rows.size)
        }

    /** Runs what waits for the main thread, which these tests run on, until [done]. */
    private suspend fun until(done: () -> Boolean) =
        withTimeout(COUNT_TIMEOUT_MS) {
            while (!done()) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(POLL_MS)
            }
        }

    @Test
    fun twoLoadsStartedAtOnceAddEachPageOnce() =
        onSession(records(TRANSACTIONS)) { session, _ ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST))
            coroutineScope {
                launch { window.loadOlder(BUDGET) }
                launch { window.loadOlder(BUDGET) }
            }
            assertEquals(newest.take(ACTIVITY_WINDOW_MAX_ROWS).map { it.id }, window.rows.map { it.recordId })
        }

    @Test
    fun theWholeSelectionIsReadFromTheDatabaseWhateverTheWindowHolds() =
        onSession(records(TRANSACTIONS)) { session, _ ->
            val window = session.activity.window
            window.open(BUDGET, ActivityWindowRequest(ActivitySortOrder.NEWEST_FIRST))
            val everything = session.activity.everyActivityRecordId(BUDGET)
            assertEquals(TRANSACTIONS, everything?.ids?.size)
            assertEquals(TRANSACTIONS.toLong(), everything?.total)
            val read = session.activity.bulkRecordFetch(BUDGET)(everything?.ids.orEmpty())
            assertEquals((1..TRANSACTIONS).sumOf { -it * 100L }, read.sumOf { it.amountMinor })
            assertTrue(window.rows.size < TRANSACTIONS)
        }

    private data class Row(
        val id: String,
        val date: String,
    )

    private val newestFirstOrder =
        ActivitySearchOrder(ActivitySortOrder.NEWEST_FIRST) { _, _ -> ActivityScanOrder(ActivitySortOrder.NEWEST_FIRST, older = true) }

    private val newest =
        (1..TRANSACTIONS)
            .map { Row(idOf(it), dateOf(it)) }
            .sortedWith(compareByDescending<Row> { it.date }.thenBy { it.id })

    private val oldest = newest.asReversed()

    private fun ids(session: TandemMobileSession): List<Row> =
        session.activity.window.rows
            .map { Row(it.recordId, it.recordDate.orEmpty()) }

    private fun onSession(check: suspend (TandemMobileSession) -> Unit): Unit =
        onSession(records(TRANSACTIONS)) { session, _ -> check(session) }

    private fun onSession(
        initial: List<RemoteBudgetRecord>,
        check: suspend (TandemMobileSession, suspend (List<RemoteBudgetRecord>) -> Unit) -> Unit,
    ): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, initial, "https://old.example.test")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                var cursor = 1
                val change: suspend (List<RemoteBudgetRecord>) -> Unit = { changed ->
                    val expected = BudgetSyncCheckpoint("generation-1", "cursor-$cursor")
                    cursor += 1
                    repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-$cursor", expected, changed)
                }
                check(session, change)
                session.stopWork()
            } finally {
                database.close()
            }
        }

    private fun records(count: Int = TRANSACTIONS): List<RemoteBudgetRecord> =
        (1..count).map { index ->
            val id = idOf(index)
            val date = dateOf(index)
            val payee = listOf("p1", "p2", "p3", "")[index % 4]
            val payeeField = if (payee.isEmpty()) "" else ""","payee":"$payee""""
            val body = """{"id":"$id","amount":-${index * 100},"account":"checking","date":${date.replace("-", "")}$payeeField}"""
            cachedRecord("transaction", id, "revision-1", body)
                .copy(recordDate = date, accountId = "checking", payeeId = payee.ifEmpty { null }, amountMinor = -index * 100L)
        }

    private fun dated(
        id: String,
        date: String,
    ) = cachedRecord(
        "transaction",
        id,
        "revision-2",
        """{"id":"$id","amount":-100,"account":"checking","date":${date.replace("-", "")}}""",
    ).copy(recordDate = date, accountId = "checking", amountMinor = -100L)

    private fun idOf(index: Int) = "t%03d".format(index)

    private fun dateOf(index: Int) = "2026-%02d-%02d".format(1 + index / 25, index % 28 + 1)

    private companion object {
        const val BUDGET = "budget-1"
        const val TRANSACTIONS = 260
        const val COUNT_TIMEOUT_MS = 20_000L
        const val POLL_MS = 50L
        const val UNPUBLISHED_MS = 3_000L
    }
}
