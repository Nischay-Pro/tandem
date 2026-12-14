package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.ui.BUDGET
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CachedBudgetCancellationTest {
    @Test
    fun aCancelledCacheReadKeepsTheSignedInUsersBudgets() =
        runBlocking {
            withSignedInSession { session, queries ->
                val reading = cancelWhileQueriesAreHeld(queries) { session.loadCachedBudgets() }

                assertTrue(reading.isCancelled)
                assertEquals(listOf(BUDGET), session.cachedBudgets.map { it.budgetId })
            }
        }

    @Test
    fun aCancelledObservationKeepsTheSignedInUsersBudgets() =
        runBlocking {
            withSignedInSession { session, queries ->
                val observing = cancelWhileQueriesAreHeld(queries) { session.observeLocalRecords(BUDGET) }

                assertTrue(observing.isCancelled)
                assertEquals(listOf(BUDGET), session.cachedBudgets.map { it.budgetId })
            }
        }

    private suspend fun CoroutineScope.cancelWhileQueriesAreHeld(
        queries: ExecutorCoroutineDispatcher,
        work: suspend () -> Unit,
    ): Job {
        val held = CountDownLatch(1)
        queries.executor.execute { held.await() }
        val job = launch(start = CoroutineStart.UNDISPATCHED) { work() }
        job.cancel()
        held.countDown()
        job.join()
        return job
    }

    private suspend fun withSignedInSession(test: suspend (TandemMobileSession, ExecutorCoroutineDispatcher) -> Unit) {
        val queries = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val database =
            Room
                .inMemoryDatabaseBuilder<TandemDatabase>()
                .setDriver(AndroidSQLiteDriver())
                .setQueryCoroutineContext(queries)
                .build()
        try {
            LocalBudgetRepository(database) { 1_000L }.applyFullSnapshot(
                budgetId = BUDGET,
                generation = "generation-1",
                cursor = "cursor-1",
                expectedCheckpoint = null,
                records =
                    listOf(
                        RemoteBudgetRecord(
                            budgetId = BUDGET,
                            recordType = "transaction",
                            recordId = "txn-1",
                            revision = "revision-1",
                            bodyJson = """{"id":"txn-1","amount":1000,"account":"checking"}""",
                            generation = "generation-1",
                        ),
                    ),
            )
            AppPreferencesStore(database).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, serverIdentity(SERVER, PRINCIPAL))
            val credentials =
                object : DeviceCredentialStore {
                    override fun read(): String =
                        """{"serverUrl":"$SERVER","token":"saved-token","deviceId":"device-1","principalId":"$PRINCIPAL","budgetIds":["$BUDGET"]}"""

                    override fun write(value: String) = Unit

                    override fun clear() = Unit
                }
            val session = TandemMobileSession(TandemApiClient(), database, { 1_000L }, credentials)
            session.restoreStoredSession()
            assertEquals(listOf(BUDGET), session.cachedBudgets.map { it.budgetId })
            test(session, queries)
        } finally {
            database.close()
            queries.close()
        }
    }

    private companion object {
        const val SERVER = "https://budget.example.test"
        const val PRINCIPAL = "person-1"
    }
}
