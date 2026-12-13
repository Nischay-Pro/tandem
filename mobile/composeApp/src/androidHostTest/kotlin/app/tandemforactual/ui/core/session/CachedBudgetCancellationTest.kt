package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.core.BUDGET_CACHE_OWNER_KEY
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CachedBudgetCancellationTest {
    @Test
    fun aCancelledCacheReadKeepsTheSignedInUsersBudgets() =
        runBlocking {
            withSignedInSession { session ->
                val reading = launch(start = CoroutineStart.UNDISPATCHED) { session.loadCachedBudgets() }
                reading.cancelAndJoin()

                assertTrue(reading.isCancelled)
                assertEquals(listOf(BUDGET), session.cachedBudgets.map { it.budgetId })
            }
        }

    @Test
    fun aCancelledObservationKeepsTheSignedInUsersBudgets() =
        runBlocking {
            withSignedInSession { session ->
                val observing = launch(start = CoroutineStart.UNDISPATCHED) { session.observeLocalRecords(BUDGET) }
                observing.cancelAndJoin()

                assertEquals(listOf(BUDGET), session.cachedBudgets.map { it.budgetId })
            }
        }

    private suspend fun withSignedInSession(test: suspend (TandemMobileSession) -> Unit) {
        val database =
            Room
                .inMemoryDatabaseBuilder<TandemDatabase>()
                .setDriver(AndroidSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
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
            AppPreferencesStore(database).putValue(BUDGET_CACHE_OWNER_KEY, budgetCacheOwner(SERVER, PRINCIPAL))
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
            test(session)
        } finally {
            database.close()
        }
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val SERVER = "https://budget.example.test"
        const val PRINCIPAL = "person-1"
    }
}
