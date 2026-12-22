package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.budgetServers
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.core.state.encodeCachedBudgetCatalog
import app.tandemforactual.ui.core.state.rememberBudgetNames
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_add_server_already_signed_in
import app.tandemforactual.ui.generated.resources.session_add_server_same_budgets
import app.tandemforactual.ui.generated.resources.session_remove_server_blocked
import app.tandemforactual.ui.generated.resources.session_sign_out_saved_servers_failed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedServersTest {
    @Test
    fun savedServersSurviveEncodingAndUnreadableTextReadsAsNone() {
        val server = SavedServer(SECOND_SERVER, "session", "owner", listOf(BudgetCatalogItem("trip", "Trip", true)))
        val state = SavedServerState(listOf(server), mapOf("X-Gate" to "b"))

        assertEquals(state, decodeSavedServers(encodeSavedServers(state)))
        assertEquals(SavedServerState(listOf(server)), decodeSavedServers(encodeSavedServers(SavedServerState(listOf(server)))))
        assertEquals(SavedServerState(), decodeSavedServers(null))
        assertEquals(SavedServerState(), decodeSavedServers("not json"))
        assertEquals(SavedServerState(), decodeSavedServers("[]"))
        assertEquals(
            SavedServerState(addingServerHeaders = mapOf("X-Ok" to "1")),
            decodeSavedServers("""{"servers":[{"serverUrl":"$SECOND_SERVER"}, 3],"addingServerHeaders":{"X-Ok":"1","X-Bad":{}}}"""),
        )
    }

    @Test
    fun addingAServerKeepsTheSignedInOneAndSavesTheNewBudgets() =
        runBlocking {
            val rig = SavedServerRig()
            val session = rig.session
            session.beginAddingServer()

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
            assertEquals(SavedServerState(session.savedServers), decodeSavedServers(rig.savedStore.read()))
            assertFalse(session.addingServer)
        }

    @Test
    fun addingTheSignedInServerAgainIsRefused() =
        runBlocking {
            val session = SavedServerRig().session

            assertFalse(session.addServerWithApiKey(FIRST_SERVER, "key", emptyMap()))

            assertEquals(uiText(Res.string.session_add_server_already_signed_in), session.signInError)
            assertEquals(emptyList(), session.savedServers)
        }

    @Test
    fun aServerListingABudgetFromAnotherServerIsRefused() =
        runBlocking {
            val database = newDatabase()
            val rig = SavedServerRig(database, addedBudgets = listOf("budget-1"))
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, rig.preferences(), withPendingWrite = false, saveOwner = false)

            assertFalse(rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap()))

            assertEquals(uiText(Res.string.session_add_server_same_budgets), rig.session.signInError)
            assertEquals(emptyList(), rig.session.savedServers)
        }

    @Test
    fun openIdReturnWithoutAMatchingSignInSavesNothing() =
        runBlocking {
            val session = SavedServerRig().session

            assertFalse(session.completeAddServerOpenId(SECOND_SERVER, "code", "unknown"))

            assertEquals(emptyList(), session.savedServers)
        }

    @Test
    fun theAddedServersHeadersNeverReachTheSignedInServer() =
        runBlocking {
            val rig = SavedServerRig()
            val session = rig.session
            session.apiClient.customHeaders = mapOf("X-First" to "a")
            session.beginAddingServer()

            session.loadActualLoginMethods(SECOND_SERVER, mapOf("X-Gate" to "b"))
            session.startActualOpenIdSignIn(SECOND_SERVER, "Phone")

            assertEquals(mapOf("X-First" to "a"), session.apiClient.customHeaders)
            assertTrue(rig.requests.isNotEmpty())
            assertTrue(rig.requests.all { it.headers["X-Gate"] == "b" && it.headers["X-First"] == null })
            assertEquals(mapOf("X-Gate" to "b"), decodeSavedServers(rig.savedStore.read()).addingServerHeaders)
        }

    @Test
    fun theAddFlowAndItsHeadersComeBackAfterARestart() =
        runBlocking {
            val rig = SavedServerRig()
            rig.session.beginAddingServer()
            rig.session.rememberAddServerHeaders(mapOf("X-Gate" to "b"))
            val restarted = SavedServerRig(savedStore = rig.savedStore).session

            restarted.loadSavedServers()

            assertTrue(restarted.addingServer)
            assertEquals(mapOf("X-Gate" to "b"), restarted.addServerHeaders)
            restarted.finishAddingServer()
            assertFalse(restarted.addingServer)
            assertNull(rig.savedStore.read())
        }

    @Test
    fun theAddedServersHeadersStayWhileItsBrowserSignInIsWaiting() =
        runBlocking {
            val rig = SavedServerRig()
            rig.session.beginAddingServer()
            rig.session.rememberAddServerHeaders(mapOf("X-Gate" to "b"))
            rig.session.openIdLoginProofState.begin(SECOND_SERVER, addsServer = true)

            rig.session.finishAddingServer()
            assertFalse(rig.session.addingServer)
            assertEquals(mapOf("X-Gate" to "b"), decodeSavedServers(rig.savedStore.read()).addingServerHeaders)

            rig.session.openIdLoginProofState.clear()
            rig.session.finishAddingServer()
            assertFalse(rig.session.addingServer)
            assertNull(rig.savedStore.read())
        }

    @Test
    fun signingInAgainToASavedServerDropsItsSavedEntry() =
        runBlocking {
            val session = SavedServerRig().session
            session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())

            session.dropSavedServer("$SECOND_SERVER/")

            assertEquals(emptyList(), session.savedServers)
        }

    @Test
    fun forgettingSavedServersReportsAStoreThatWontClear() =
        runBlocking {
            val store = FlakyStore()
            val session = SavedServerRig(savedStore = store).session
            session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            store.failing = true

            assertFalse(session.forgetSavedServers())

            assertEquals(listOf(SECOND_SERVER), session.savedServers.map { it.serverUrl })
        }

    @Test
    fun signingOutStopsBeforeAnythingGoesWhenSavedServersCantBeForgotten() =
        runBlocking {
            val store = FlakyStore()
            val rig = SavedServerRig(savedStore = store)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            store.failing = true

            assertFalse(rig.session.signOutAndClearLocalData())

            assertEquals(uiText(Res.string.session_sign_out_saved_servers_failed), rig.session.signOutError)
            assertEquals(storedSession(FIRST_SERVER, FIRST_PRINCIPAL), rig.credentials.read())
            assertEquals(listOf(SECOND_SERVER), rig.session.savedServers.map { it.serverUrl })
        }

    @Test
    fun removingASavedServerErasesItsBudgetsAndSignIn() =
        runBlocking {
            val database = newDatabase()
            val rig = SavedServerRig(database)
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = false, saveOwner = false)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            preferences.claimBudgets(second.owner, listOf("budget-1"))

            val names = encodeCachedBudgetCatalog(listOf(BudgetCatalogItem("budget-1", "Household", false)))
            val catalogVersion = rig.session.budgetCatalogVersion

            assertTrue(rig.session.removeSavedServer(second, vault = null))

            assertTrue(rig.session.budgetCatalogVersion > catalogVersion, "the saved names are read again")
            val remembered = rememberBudgetNames(names, rig.session.budgets, rig.session.localBudgetIdsOnDevice())
            assertEquals(emptyList(), decodeCachedBudgetCatalog(remembered))
            assertEquals(emptyList(), rig.session.savedServers)
            assertEquals(emptyList(), LocalBudgetRepository(database) { 1_000L }.findCachedBudgetIds())
            assertEquals(emptyMap(), budgetServers(preferences.read()))
        }

    @Test
    fun aSavedServerWithUnsentChangesIsKept() =
        runBlocking {
            val database = newDatabase()
            val rig = SavedServerRig(database)
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = true, saveOwner = false)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            preferences.claimBudgets(second.owner, listOf("budget-1"))

            assertFalse(rig.session.removeSavedServer(second, vault = null))

            assertEquals(uiText(Res.string.session_remove_server_blocked), rig.session.serverSwitchError)
            assertEquals(listOf(SECOND_SERVER), rig.session.savedServers.map { it.serverUrl })
            assertEquals(listOf("budget-1"), LocalBudgetRepository(database) { 1_000L }.findCachedBudgetIds())
        }
}
