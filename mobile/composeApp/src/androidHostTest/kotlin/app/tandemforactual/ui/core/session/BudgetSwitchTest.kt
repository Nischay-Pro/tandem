package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.deleteTransaction
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetSwitchTest {
    @Test
    fun switchingBudgetsShowsNothingOfThePreviousOneInEitherDirection() =
        runBlocking {
            val database = newDatabase()
            try {
                seed(database, "household")
                seed(database, "private")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                var observing: Job = launch { session.observeLocalRecords("household") }
                for ((from, to) in listOf("household" to "private", "private" to "household")) {
                    waitForRecords(session, from)
                    observing.cancelAndJoin()
                    observing = launch(start = CoroutineStart.UNDISPATCHED) { session.observeLocalRecords(to) }
                    assertEquals(to, session.recordsBudgetId)
                    assertEquals("", session.activity.activityTransactionPageBudgetId)
                    assertTrue(session.activity.activityTransactionRecords.isEmpty())
                    assertTrue(session.transactionRecords.none { it.budgetId == from })
                    assertTrue(session.accountRecords.none { it.budgetId == from })
                    session.activity.ensureActivityTransactionsLoaded(to)
                    assertEquals(listOf("$to-txn"), session.activity.activityTransactionRecords.map { it.recordId })
                }
                observing.cancelAndJoin()
            } finally {
                database.close()
            }
        }

    @Test
    fun aSyncOfThePreviousBudgetFinishingLateChangesNothing() =
        runBlocking {
            val database = newDatabase()
            try {
                seed(database, "household")
                seed(database, "private")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val first = launch { session.observeLocalRecords("household") }
                waitForRecords(session, "household")
                first.cancelAndJoin()
                assertEquals("", session.observedBudgetId)
                session.loadLocalRecords("private")
                assertTrue(session.accountRecords.any { it.budgetId == "household" })
                assertFalse(session.isObservedBudget("private"))

                val second = launch { session.observeLocalRecords("private") }
                waitForRecords(session, "private")
                session.activity.ensureActivityTransactionsLoaded("private")
                session.loadLocalRecords("household")
                session.activity.refreshActivityTransactionPages("household")
                yield()

                assertEquals("private", session.recordsBudgetId)
                assertTrue(session.accountRecords.all { it.budgetId == "private" })
                assertTrue(session.transactionRecords.all { it.budgetId == "private" })
                assertEquals(listOf("private-txn"), session.activity.activityTransactionRecords.map { it.recordId })
                second.cancelAndJoin()
            } finally {
                database.close()
            }
        }

    @Test
    fun observingTheBudgetJustChosenKeepsItsFirstPageAndEveryResetIsSeen() =
        runBlocking {
            val database = newDatabase()
            try {
                seed(database, "household")
                seed(database, "private")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.clearBudgetRecordLists()
                val generation = session.activity.activityTransactionPageGeneration
                session.activity.loadMoreActivityTransactions("private")
                val observing = launch(start = CoroutineStart.UNDISPATCHED) { session.observeLocalRecords("private") }

                assertEquals("private", session.activity.activityTransactionPageBudgetId)
                assertEquals(listOf("private-txn"), session.activity.activityTransactionRecords.map { it.recordId })
                session.clearBudgetRecordLists()
                assertTrue(session.activity.activityTransactionPageGeneration > generation + 1)
                observing.cancelAndJoin()
            } finally {
                database.close()
            }
        }

    @Test
    fun resettingAnEmptyListRaisesNothingSoAFailedLoadCannotLoopHome() =
        runBlocking {
            val database = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val generation = session.activity.activityTransactionPageGeneration
                repeat(3) { session.clearBudgetRecordLists() }

                assertEquals(generation, session.activity.activityTransactionPageGeneration)
            } finally {
                database.close()
            }
        }

    @Test
    fun aResetWhileTheFirstPageIsHeldRaisesTheGenerationAndThePageLoadsAgain() =
        runBlocking {
            val database = newDatabase()
            try {
                seed(database, "private")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val generation = session.activity.activityTransactionPageGeneration
                val held = launch(start = CoroutineStart.UNDISPATCHED) { session.activity.loadMoreActivityTransactions("private") }
                assertEquals("private", session.activity.activityTransactionPageBudgetId)
                session.clearBudgetRecordLists()
                held.join()

                assertTrue(session.activity.activityTransactionPageGeneration > generation)
                assertEquals("", session.activity.activityTransactionPageBudgetId)
                session.activity.ensureActivityTransactionsLoaded("private")
                assertEquals(listOf("private-txn"), session.activity.activityTransactionRecords.map { it.recordId })
            } finally {
                database.close()
            }
        }

    @Test
    fun aSlowLoadOfThePreviousBudgetsActivityIsDropped() =
        runBlocking {
            val database = newDatabase()
            try {
                seed(database, "household")
                seed(database, "private")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val slow = launch(start = CoroutineStart.UNDISPATCHED) { session.activity.loadMoreActivityTransactions("household") }
                session.clearBudgetRecordLists()
                val observing = launch(start = CoroutineStart.UNDISPATCHED) { session.observeLocalRecords("private") }
                slow.join()

                assertTrue(session.activity.activityTransactionRecords.isEmpty())
                session.activity.ensureActivityTransactionsLoaded("private")
                assertEquals(listOf("private-txn"), session.activity.activityTransactionRecords.map { it.recordId })
                observing.cancelAndJoin()
            } finally {
                database.close()
            }
        }

    @Test
    fun aTransactionOfAnotherBudgetCanNotBeEditedDeletedOrAddedAgain() =
        runBlocking {
            val database = newDatabase()
            try {
                seed(database, "household")
                seed(database, "private")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val observing = launch { session.observeLocalRecords("private") }
                waitForRecords(session, "private")

                assertFalse(session.transactions.updateTransaction("private", "household-txn", "9.00", "x", -700, "Spending"))
                assertFalse(session.transactions.deleteTransaction("private", "household-txn"))
                assertFalse(
                    session.transactions.createTransaction("private", "household-account", null, null, "7.00", "2026-12-01", "", null),
                )

                val repository = LocalBudgetRepository(database) { 1_000L }
                assertTrue(repository.readPendingWrites("private").isEmpty())
                assertTrue(repository.readPendingWrites("household").isEmpty())
                observing.cancelAndJoin()
            } finally {
                database.close()
            }
        }

    @Test
    fun aLoadHeldInTheMiddleOfItsReadsDropsEverythingOnceTheBudgetHasChanged() =
        runBlocking {
            val gate = GatedDispatcher()
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(gate)
                    .build()
            try {
                seed(database, "household")
                seed(database, "private")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.observedBudgetId = "household"
                gate.held = true
                val load = launch(start = CoroutineStart.UNDISPATCHED) { session.loadLocalRecords("household") }
                session.observedBudgetId = "private"
                session.recordsBudgetId = "private"
                gate.release()
                load.join()

                assertTrue(session.accountRecords.isEmpty())
                assertTrue(session.transactionRecords.isEmpty())
                assertTrue(session.payeeRecords.isEmpty())
                assertEquals("", session.cachedSnapshotBudgetId)
            } finally {
                gate.release()
                database.close()
            }
        }

    private class GatedDispatcher : CoroutineDispatcher() {
        var held = false
        private val queued = mutableListOf<Pair<CoroutineContext, Runnable>>()

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            if (held) synchronized(queued) { queued += context to block } else Dispatchers.IO.dispatch(context, block)
        }

        fun release() {
            held = false
            val waiting = synchronized(queued) { queued.toList().also { queued.clear() } }
            waiting.forEach { (context, block) -> Dispatchers.IO.dispatch(context, block) }
        }
    }

    private suspend fun waitForRecords(
        session: TandemMobileSession,
        budgetId: String,
    ) {
        while (session.accountRecords.none { it.budgetId == budgetId } || session.transactionRecords.none { it.budgetId == budgetId }) {
            delay(10)
        }
    }

    private suspend fun seed(
        database: TandemDatabase,
        budgetId: String,
    ) {
        LocalBudgetRepository(database) { 1_000L }.applyFullSnapshot(
            budgetId = budgetId,
            generation = "generation-1",
            cursor = "cursor-1",
            expectedCheckpoint = null,
            records =
                listOf(
                    record(budgetId, "account", "$budgetId-account", """{"id":"$budgetId-account","name":"$budgetId checking"}"""),
                    record(
                        budgetId,
                        "transaction",
                        "$budgetId-txn",
                        """{"id":"$budgetId-txn","amount":-777,"account":"$budgetId-account","date":20261201}""",
                    ),
                ),
        )
    }

    private fun record(
        budgetId: String,
        type: String,
        id: String,
        body: String,
    ) = RemoteBudgetRecord(budgetId, type, id, "revision-1", body, "generation-1")
}
