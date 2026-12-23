package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.core.state.AccountActivitySnapshot
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.io.IOException
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionIsolationTest {
    @Test
    fun anotherBudgetsRecordsNeverReplaceTheOpenBudgets() =
        runBlocking {
            val database = newDatabase()
            try {
                seedAccount(database, "budget-1", "checking")
                seedAccount(database, "budget-2", "savings")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.observedBudgetId = "budget-1"

                session.loadLocalRecords("budget-2")
                assertTrue(session.accountRecords.isEmpty())
                assertEquals("", session.cachedSnapshotBudgetId)

                session.loadLocalRecords("budget-1")
                assertEquals("checking", session.accountRecords.single().recordId)
                assertEquals("budget-1", session.cachedSnapshotBudgetId)
            } finally {
                database.close()
            }
        }

    @Test
    fun theObservedBudgetIsKnownOnlyWhileItsRecordsAreObserved() =
        runBlocking {
            val database = newDatabase()
            try {
                seedAccount(database, "budget-1", "checking")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val observing = launch { session.observeLocalRecords("budget-1") }
                yield()
                assertEquals("budget-1", session.observedBudgetId)
                assertTrue(session.isObservedBudget("budget-1"))
                assertFalse(session.isObservedBudget("budget-2"))

                observing.cancelAndJoin()
                assertEquals("", session.observedBudgetId)
                assertTrue(session.isObservedBudget("budget-1"))
                assertFalse(session.isObservedBudget("budget-2"))
            } finally {
                database.close()
            }
        }

    @Test
    fun aFinishedSyncCountsOnlyForTheBudgetThatSynced() {
        val session = TandemMobileSession(TandemApiClient(), null, { 1_000L })
        assertFalse(session.syncComplete("budget-1"))

        session.syncCompleteBudgetId = "budget-1"

        assertTrue(session.syncComplete("budget-1"))
        assertFalse(session.syncComplete("budget-2"))
        assertFalse(session.syncComplete(""))
    }

    @Test
    fun lockingABudgetForgetsItsFinishedSyncButNotAnothers() =
        runBlocking {
            val main = newDatabase()
            val vault = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), main, { 1_000L })
                session.bindEncryptedBudgetDatabase("budget-1", vault)
                session.syncCompleteBudgetId = "budget-1"
                session.unbindEncryptedBudgetDatabase()
                assertFalse(session.syncComplete("budget-1"))

                session.syncCompleteBudgetId = "budget-2"
                session.bindEncryptedBudgetDatabase("budget-1", vault)
                assertTrue(session.syncComplete("budget-2"))
            } finally {
                main.close()
                vault.close()
            }
        }

    @Test
    fun resettingActivityForgetsEveryAccountsSnapshot() {
        val session = TandemMobileSession(TandemApiClient(), null, { 1_000L })
        session.activity.cacheAccountActivity("budget-1", "checking", AccountActivitySnapshot(emptyList(), 0, false))
        assertNotNull(session.activity.cachedAccountActivity("budget-1", "checking"))

        session.activity.reset()

        assertNull(session.activity.cachedAccountActivity("budget-1", "checking"))
    }

    @Test
    fun signInChecksKeepTheSignedInServersHeadersAndNeverSendThemElsewhere() =
        runBlocking {
            val client = TandemApiClient(http = HttpClient(MockEngine { throw IOException("offline") }))
            client.restoreStoredSession(
                """{"serverUrl":"https://budget.example.com","token":"t","deviceId":"d","principalId":"p",""" +
                    """"budgetIds":[],"headers":{"X-Proxy":"home"}}""",
            )
            val session = TandemMobileSession(client, null, { 1_000L })
            assertTrue(session.acceptAuthenticatedIdentity(AuthenticatedDevice("d", "p", emptyList()), previousSession = null))
            val home = mapOf("X-Proxy" to "home")
            assertEquals(home, session.connectedServerHeaders)

            session.loadActualLoginMethods("https://budget.example.com")
            assertEquals(home, client.customHeaders)

            session.loadActualLoginMethods("https://other.example.com")
            assertEquals(emptyMap<String, String>(), client.customHeaders)

            session.loadActualLoginMethods("https://other.example.com", mapOf("X-Proxy" to "other"))
            assertEquals(mapOf("X-Proxy" to "other"), client.customHeaders)

            session.restoreConnectedServerHeaders()
            assertEquals(home, client.customHeaders)

            session.updateCustomHeaders(mapOf("X-Proxy" to "rotated"))
            assertEquals(mapOf("X-Proxy" to "rotated"), session.connectedServerHeaders)
        }

    private suspend fun seedAccount(
        database: TandemDatabase,
        budgetId: String,
        accountId: String,
    ) {
        val repository = LocalBudgetRepository(database) { 1_000L }
        repository.applyFullSnapshot(
            budgetId = budgetId,
            generation = "generation-1",
            cursor = "cursor-1",
            expectedCheckpoint = null,
            records =
                listOf(
                    RemoteBudgetRecord(
                        budgetId = budgetId,
                        recordType = "account",
                        recordId = accountId,
                        revision = "revision-1",
                        bodyJson = """{"id":"$accountId","name":"$accountId"}""",
                        generation = "generation-1",
                    ),
                ),
        )
    }

    private fun newDatabase(): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
}
