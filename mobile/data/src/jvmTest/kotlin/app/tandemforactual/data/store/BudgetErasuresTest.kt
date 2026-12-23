package app.tandemforactual.data.store

import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Rule
import org.junit.rules.Timeout

class BudgetErasuresTest : BudgetSyncCoordinatorFixtures() {
    /** A test that hangs fails here, with where it's stuck, instead of holding up the whole run. */
    @get:Rule
    val limit: Timeout = Timeout.seconds(60)

    /** Records which budgets a sync tied to this server. */
    private class ClaimingLock :
        WriteLock,
        BudgetServerLock {
        val claimed: MutableList<String> = CopyOnWriteArrayList()

        override suspend fun reason(): ReadOnlyReason? = null

        override suspend fun serverReason(budgetId: String): ReadOnlyReason? = null

        override suspend fun claim(budgetId: String): Boolean {
            claimed += budgetId
            return true
        }
    }

    @Test
    fun aSyncUnderWayAndOneWaitingWriteNothingBackAfterAnErase() =
        runBlocking {
            val database = newDatabase()
            try {
                val lock = ClaimingLock()
                val repository = LocalBudgetRepository(database, writeLock = lock) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val asked = CompletableDeferred<Unit>()
                val answer = CompletableDeferred<Unit>()
                remote.snapshotHandler = { _, _ ->
                    asked.complete(Unit)
                    answer.await()
                    error("The copy was erased")
                }
                val running = async { runCatching { BudgetSyncCoordinator(repository, remote).synchronize(BUDGET) } }
                asked.await()
                val waiting = async { runCatching { BudgetSyncCoordinator(repository, remote).synchronize(BUDGET) } }
                val erase = async { withoutSyncing { database.eraseEverything(mapOf("theme" to "dark")) } }
                repeat(YIELDS) { yield() }

                answer.complete(Unit)
                erase.await()

                assertEquals(true, running.await().isFailure)
                assertEquals(true, waiting.await().exceptionOrNull() is BudgetsErasedException)
                assertEquals(listOf(BUDGET), lock.claimed, "only the sync that ran before the erase")
                assertNull(database.budgetSyncStateDao().find(BUDGET))
                assertEquals(emptySet(), repository.localBudgetIds())
                assertEquals(mapOf("theme" to "dark"), AppPreferencesStore(database).read())
            } finally {
                database.close()
            }
        }

    @Test
    fun aSyncStartedAfterAnEraseWorks() =
        runBlocking {
            val database = newDatabase()
            try {
                withoutSyncing { database.eraseEverything(emptyMap()) }
                val repository = LocalBudgetRepository(database) { 100L }

                BudgetSyncCoordinator(repository, FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))).synchronize(BUDGET)

                assertEquals(setOf(BUDGET), repository.localBudgetIds())
            } finally {
                database.close()
            }
        }

    @Test
    fun workFromBeforeAnEraseStops() {
        val began = budgetErasures.value
        stopIfErasedSince(began)
        noteBudgetErasure()
        assertFailsWith<BudgetsErasedException> { stopIfErasedSince(began) }
    }

    @Test
    fun aFailureFromBeforeAnEraseLeavesNoRow() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val began = budgetErasures.value
                noteBudgetErasure()

                assertFailsWith<BudgetsErasedException> { repository.markSyncFailed(BUDGET, "connection-lost", began) }

                assertNull(database.budgetSyncStateDao().find(BUDGET))
            } finally {
                database.close()
            }
        }

    private companion object {
        const val YIELDS = 20
    }
}
