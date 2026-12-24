package app.tandemforactual.ui.core.state

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.observeSearchableTransactions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoredCountingRowsTest {
    private val records =
        CountingRecordSet(
            listOf(record("category", "groceries", json = """{"cat_group":"living"}""")),
            emptyList(),
            listOf(record("payee", "to-savings", json = """{"name":"Transfer","transfer_acct":"savings"}""")),
            listOf(record("account", "checking", json = "{}"), record("account", "savings", json = "{}")),
        )

    private fun transaction(
        id: String,
        amount: Long,
        category: String?,
        payee: String? = null,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        revision = "r-$id",
        bodyJson = """{"id":"$id","account":"checking","date":"2026-12-05","amount":$amount}""",
        generation = "g",
        recordDate = "2026-12-05",
        accountId = "checking",
        categoryId = category,
        payeeId = payee,
        amountMinor = amount,
    )

    private fun inputs(rows: CountingRows) =
        CountingInputs(BUDGET, rows, records, emptyMap(), "USD", emptyList(), MonthStart(1, previousWorkingDay = false), "2026-12-20")

    @Test
    fun countingReadFromTheStoredRowsEqualsCountingFromTheLoadedOnes() =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val stored =
                    listOf(
                        transaction("t1", -6_348, "groceries", "payee-1"),
                        transaction("t2", -4_120, "groceries"),
                        transaction("t3", -50_000, null, "to-savings"),
                    )
                repository.applyFullSnapshot(BUDGET, "g", "c1", null, stored)
                val loaded = repository.observeSearchableTransactions(BUDGET).first()

                val fromRows = requireNotNull(inputs(CountingRows.Held(loaded)).build())
                val fromStore = requireNotNull(inputs(CountingRows.Stored(repository, 1)).build())

                val december = CountingWindow("2026-12-01", "2026-12-31", soFar = false)
                assertEquals(fromRows.todayBalances.byAccount, fromStore.todayBalances.byAccount)
                assertEquals(fromRows.counting.flows(december), fromStore.counting.flows(december))
                assertEquals(fromRows.counting.book.transactions, fromStore.counting.book.transactions)
                assertEquals(3, fromStore.counting.book.transactions.size)
            } finally {
                database.close()
            }
        }

    @Test
    fun theStoredRowsCountAsTheSameInputsUntilTheirVersionChanges() {
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder<TandemDatabase>().setDriver(AndroidSQLiteDriver()).build()
            try {
                val repository = LocalBudgetRepository(database) { 100L }

                assertTrue(inputs(CountingRows.Stored(repository, 1)).sameAs(inputs(CountingRows.Stored(repository, 1))))
                assertFalse(inputs(CountingRows.Stored(repository, 1)).sameAs(inputs(CountingRows.Stored(repository, 2))))
            } finally {
                database.close()
            }
        }
    }

    @Test
    fun aBuildForARepositoryNoLongerInUseEndsQuietlyAndOneStillInUseCounts() {
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder<TandemDatabase>().setDriver(AndroidSQLiteDriver()).build()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applyFullSnapshot(BUDGET, "g", "c1", null, listOf(transaction("t1", -6_348, "groceries", "payee-1")))

                assertNull(inputs(CountingRows.Stored(repository, 1) { false }).build())
                assertNotNull(inputs(CountingRows.Stored(repository, 2) { true }).build())
            } finally {
                database.close()
            }
        }
    }

    private companion object {
        const val BUDGET = "budget"
    }
}
