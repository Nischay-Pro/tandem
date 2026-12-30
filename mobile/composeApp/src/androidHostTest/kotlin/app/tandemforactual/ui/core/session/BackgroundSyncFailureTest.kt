package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_device_offline
import app.tandemforactual.ui.generated.resources.session_api_invalid_device_credential
import app.tandemforactual.ui.generated.resources.session_sync_open_budget_first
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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackgroundSyncFailureTest {
    private val offline =
        SyncPresentationState().failed(uiText(Res.string.session_api_device_offline), ADDRESS_UNREACHABLE_ERROR_CODE)

    @Test
    fun anExpiredSignInReplacesAnOlderOfflineError() =
        withExpiredSession { session ->
            session.syncPresentation = offline

            assertNull(session.synchronize("budget-1", null, background = true))

            assertEquals(uiText(Res.string.session_api_invalid_device_credential), session.syncError)
            assertEquals(SyncRecovery.SIGN_IN, session.syncRecovery)
            assertTrue(session.isServerReachable)
        }

    @Test
    fun aBackgroundFailureStaysQuietWithNoErrorShown() =
        withExpiredSession { session ->
            assertNull(session.synchronize("budget-1", null, background = true))

            assertNull(session.syncError)
        }

    @Test
    fun anotherBudgetsFailureLeavesTheOpenBudgetsErrorAlone() =
        withExpiredSession { session ->
            session.syncPresentation = offline
            session.observedBudgetId = "budget-2"

            assertNull(session.synchronize("budget-1", null, background = true))

            assertEquals(offline, session.syncPresentation)
        }

    @Test
    fun aFailureThatArrivesAfterSwitchingBudgetsIsNotShownOnTheNewOne() =
        withExpiredSession { session ->
            session.observedBudgetId = "budget-2"
            session.budgets = listOf(BudgetCatalogItem("budget-1", "Home", isEncrypted = true))

            assertNull(session.synchronize("budget-1", null))

            assertNull(session.syncError)
            assertFalse(session.isSyncing)
            assertEquals(setOf("budget-1"), session.hiddenSyncFailures)
            val listed = session.budgetSyncOverview("budget-2").single()
            assertTrue(listed.locked)
            assertTrue(listed.failed)
        }

    @Test
    fun aSyncOfTheOldBudgetRefusedAfterSwitchingIsNotShownOnTheNewOne() =
        withExpiredSession { session ->
            val vault = newDatabase()
            session.bindEncryptedBudgetDatabase("budget-2", vault)
            session.observedBudgetId = "budget-2"
            assertNull(session.synchronize("budget-1", null))
            assertNull(session.syncError)

            session.observedBudgetId = "budget-1"
            assertNull(session.synchronize("budget-1", null))
            assertEquals(uiText(Res.string.session_sync_open_budget_first), session.syncError)
            vault.close()
        }

    @Test
    fun aSyncOfTheOldBudgetLeavesTheNewOnesFinishedDownloadAlone() =
        withExpiredSession { session ->
            session.observedBudgetId = "budget-2"
            session.syncCompleteBudgetId = "budget-2"
            session.syncedTransactionCount = 12

            assertNull(session.synchronize("budget-1", null))

            assertEquals("budget-2", session.syncCompleteBudgetId)
            assertEquals(12, session.syncedTransactionCount)

            session.observedBudgetId = "budget-1"
            assertNull(session.synchronize("budget-1", null))
            assertNull(session.syncCompleteBudgetId)
        }

    @Test
    fun switchingBudgetsLeavesTheOldBudgetsErrorBehind() =
        withExpiredSession { session ->
            assertNull(session.synchronize("budget-1", null))
            session.budgetPasswordRejection = "invalid_budget_password"

            session.whileObserving("budget-1") {
                assertEquals(uiText(Res.string.session_api_invalid_device_credential), session.syncError)
                assertEquals("invalid_budget_password", session.budgetPasswordRejection)
            }
            session.whileObserving("budget-2") {
                assertNull(session.syncError)
                assertEquals(SyncRecovery.RETRY, session.syncRecovery)
                assertNull(session.budgetPasswordRejection)
            }
        }

    private suspend fun TandemMobileSession.whileObserving(
        budgetId: String,
        check: () -> Unit,
    ) = coroutineScope {
        val observing = launch(start = CoroutineStart.UNDISPATCHED) { observeLocalRecords(budgetId) }
        check()
        observing.cancelAndJoin()
    }

    private fun withExpiredSession(block: suspend (TandemMobileSession) -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = false, saveOwner = false)
                preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
                val session =
                    TandemMobileSession(
                        TandemApiClient(http = expiredServer(), budgetFiles = NoBudgetFiles),
                        database,
                        { 1_000L },
                        memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                    )
                session.restoreStoredSession()
                assertTrue(session.isAuthenticated)
                block(session)
                session.stopWork()
                // Nothing of the session may still be reading when its database closes.
                session.sessionScope.coroutineContext.job
                    .cancelAndJoin()
            } finally {
                database.close()
            }
        }

    private fun expiredServer() =
        HttpClient(
            MockEngine {
                respond(
                    """{"status":"error","reason":"unauthorized","details":"token-expired"}""",
                    HttpStatusCode.Unauthorized,
                    headersOf("Content-Type", "application/json"),
                )
            },
        )

    private object NoBudgetFiles : ActualBudgetFiles {
        override fun open(budgetId: String): ActualDatabase? = null

        override fun install(
            budgetId: String,
            bytes: ByteArray,
        ): ActualDatabase = error("Nothing is downloaded with an expired sign-in")

        override fun remove(budgetId: String) = Unit

        override fun snapshot(
            budgetId: String,
            write: (path: String) -> Unit,
        ): ByteArray = ByteArray(0)

        override fun retire(
            budgetId: String,
            label: String,
        ) = Unit
    }
}
