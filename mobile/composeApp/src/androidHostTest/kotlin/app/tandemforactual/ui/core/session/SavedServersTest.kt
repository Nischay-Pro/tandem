package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.ui.core.BUDGET_CACHE_OWNER_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_add_server_already_signed_in
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_pending
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedServersTest {
    @Test
    fun savedServersSurviveEncodingAndUnreadableTextReadsAsNone() {
        val server = SavedServer(SECOND_SERVER, "session", "owner", listOf(BudgetCatalogItem("trip", "Trip", true)))

        assertEquals(listOf(server), decodeSavedServers(encodeSavedServers(listOf(server))))
        assertEquals(emptyList(), decodeSavedServers(null))
        assertEquals(emptyList(), decodeSavedServers("not json"))
        assertEquals(emptyList(), decodeSavedServers("""[{"serverUrl":"$SECOND_SERVER"}, 3]"""))
    }

    @Test
    fun addingAServerKeepsTheSignedInOneAndSavesTheNewBudgets() =
        runBlocking {
            val store = memoryStore()
            val session = signedInSession(store)

            assertTrue(session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap()))

            assertEquals(FIRST_SERVER, session.apiClient.currentServerUrl)
            assertEquals(listOf(SECOND_SERVER), session.savedServers.map { it.serverUrl })
            assertEquals(
                listOf("trip"),
                session.savedServers
                    .single()
                    .budgets
                    .map { it.budgetId },
            )
            assertEquals(setOf("trip"), session.savedServerBudgetIds())
            assertEquals(session.savedServers, decodeSavedServers(store.read()))
        }

    @Test
    fun addingTheSignedInServerAgainIsRefused() =
        runBlocking {
            val session = signedInSession(memoryStore())

            assertFalse(session.addServerWithApiKey(FIRST_SERVER, "key", emptyMap()))

            assertEquals(uiText(Res.string.session_add_server_already_signed_in), session.signInError)
            assertEquals(emptyList(), session.savedServers)
        }

    @Test
    fun openIdReturnWithoutAMatchingSignInSavesNothing() =
        runBlocking {
            val session = signedInSession(memoryStore())

            assertFalse(session.completeAddServerOpenId(SECOND_SERVER, "code", "unknown", emptyMap()))

            assertEquals(emptyList(), session.savedServers)
        }

    @Test
    fun switchingServersKeepsEachServersBudgetsOnTheDevice() =
        runBlocking {
            val database = newDatabase()
            val repository = LocalBudgetRepository(database) { 1_000L }
            seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
            val session = signedInSession(memoryStore(), database)
            AppPreferencesStore(database).putValue(BUDGET_CACHE_OWNER_KEY, budgetCacheOwner(FIRST_SERVER, FIRST_PRINCIPAL))
            session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())

            assertTrue(session.switchToSavedServer(session.savedServers.single()))

            assertEquals(SECOND_SERVER, session.apiClient.currentServerUrl)
            assertEquals(listOf(FIRST_SERVER), session.savedServers.map { it.serverUrl })
            assertEquals(budgetCacheOwner(SECOND_SERVER, SECOND_PRINCIPAL), AppPreferencesStore(database).read()[BUDGET_CACHE_OWNER_KEY])
            assertEquals(listOf("budget-1"), repository.findCachedBudgetIds())
            assertNull(session.serverSwitchError)
            withTimeout(5_000) { while (session.budgetCatalogVersion < 2 || session.isLoadingBudgets) delay(10) }

            assertTrue(session.switchToSavedServer(session.savedServers.single()))

            assertEquals(FIRST_SERVER, session.apiClient.currentServerUrl)
            assertEquals(listOf(SECOND_SERVER), session.savedServers.map { it.serverUrl })
        }

    @Test
    fun switchingWaitsForChangesTheServerDoesNotHaveYet() =
        runBlocking {
            val database = newDatabase()
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = true)
            val session = signedInSession(memoryStore(), database)
            session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())

            assertFalse(session.switchToSavedServer(session.savedServers.single()))

            assertEquals(uiText(Res.string.session_server_switch_blocked_pending), session.serverSwitchError)
            assertEquals(FIRST_SERVER, session.apiClient.currentServerUrl)
        }

    @Test
    fun signingInAgainToASavedServerDropsItsSavedEntry() =
        runBlocking {
            val session = signedInSession(memoryStore())
            session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())

            session.dropSavedServer("$SECOND_SERVER/")

            assertEquals(emptyList(), session.savedServers)
        }

    private fun signedInSession(
        store: DeviceCredentialStore,
        database: TandemDatabase? = null,
    ): TandemMobileSession {
        val apiClient = TandemApiClient(http = fakeServer("other"))
        val device = runBlocking { apiClient.restoreStoredSession(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)) }
        return TandemMobileSession(
            apiClient,
            database,
            { 1_000L },
            savedServerStore = store,
            newServerClient = { TandemApiClient(http = fakeServer("trip")) },
        ).also { it.authenticatedDevice = device }
    }

    private fun fakeServer(budgetId: String) =
        HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                val body =
                    when {
                        path.endsWith("/account/login") -> {
                            """{"status":"ok","data":{"token":"new-token"}}"""
                        }

                        path.endsWith("/account/validate") -> {
                            """{"status":"ok","data":{"validated":true}}"""
                        }

                        path.endsWith("/sync/list-user-files") -> {
                            """{"status":"ok","data":[{"fileId":"f-$budgetId","groupId":"$budgetId","name":"Trip","encryptKeyId":null}]}"""
                        }

                        else -> {
                            """{"status":"ok","data":{}}"""
                        }
                    }
                respond(body, HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
            },
        )

    private fun memoryStore() =
        object : DeviceCredentialStore {
            private var value: String? = null

            override fun read(): String? = value

            override fun write(value: String) {
                this.value = value
            }

            override fun clear() {
                value = null
            }
        }

    private companion object {
        const val FIRST_SERVER = "https://first.example.test"
        const val SECOND_SERVER = "https://second.example.test"
        const val FIRST_PRINCIPAL = "actual:first.example.test"
        const val SECOND_PRINCIPAL = "actual:second.example.test"
    }
}
