package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.budgetServers
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.readOnlyReason
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.ui.core.BUDGET_CACHE_OWNER_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_pending
import app.tandemforactual.ui.generated.resources.session_server_switch_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_pending_other_account
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ServerSwitchTest {
    @Test
    fun eachBudgetStaysWithItsServerAcrossSwitches() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = false)
            val session = rig.session
            session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val secondOwner = session.savedServers.single().owner

            assertTrue(session.switchToSavedServer(session.savedServers.single()))

            assertEquals(SECOND_SERVER, session.apiClient.currentServerUrl)
            assertEquals(listOf(FIRST_SERVER), session.savedServers.map { it.serverUrl })
            assertEquals(secondOwner, preferences.read()[BUDGET_CACHE_OWNER_KEY])
            assertEquals(mapOf("budget-1" to firstOwner), budgetServers(preferences.read()))
            assertEquals(SECOND_SERVER, rig.credentials.read()?.let(::serverOf))
            assertEquals(listOf("budget-1"), LocalBudgetRepository(rig.database!!) { 1_000L }.findCachedBudgetIds())
            assertEquals(setOf("budget-1"), session.otherServerBudgetIds)
            assertEquals(ReadOnlyReason.OTHER_SERVER, PreferenceWriteLock(rig.database).reasonFor("budget-1"))
            assertNull(session.serverSwitchError)
            withTimeout(5_000) { while (session.isLoadingBudgets) delay(10) }

            assertTrue(session.switchToSavedServer(session.savedServers.single()))

            assertEquals(FIRST_SERVER, session.apiClient.currentServerUrl)
            assertEquals(listOf(SECOND_SERVER), session.savedServers.map { it.serverUrl })
            assertNull(PreferenceWriteLock(rig.database).reasonFor("budget-1"))
        }

    @Test
    fun aBudgetLeftSelectedFromTheOtherServerIsReadOnlyAndTakesNoEdits() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = false)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            rig.session.switchToSavedServer(rig.session.savedServers.single())
            preferences.putValue("selectedBudgetId", "budget-1")

            assertEquals(ReadOnlyReason.OTHER_SERVER, readOnlyReason(preferences.read()))
            val repository = LocalBudgetRepository(rig.database!!, writeLock = PreferenceWriteLock(rig.database)) { 1_000L }
            val refused = assertFailsWith<BudgetReadOnlyException> { repository.enqueueWrite(edit("edit-2")) }
            assertEquals(ReadOnlyReason.OTHER_SERVER, refused.reason)
        }

    @Test
    fun unsentChangesHoldUpTheSwitch() =
        runBlocking {
            val (rig, _) = rigWithBudget(withPendingWrite = true)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())

            assertFalse(rig.session.switchToSavedServer(rig.session.savedServers.single()))

            assertEquals(uiText(Res.string.session_server_switch_blocked_pending), rig.session.serverSwitchError)
            assertEquals(FIRST_SERVER, rig.session.apiClient.currentServerUrl)
            assertEquals(listOf(SECOND_SERVER), rig.session.savedServers.map { it.serverUrl })
        }

    @Test
    fun changesWaitingForTheOtherServerDontHoldUpSwitchingBackToIt() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = true)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            preferences.putValue(BUDGET_CACHE_OWNER_KEY, second.owner)
            rig.session.authenticatedDevice = rig.session.apiClient.restoreStoredSession(second.session)
            rig.session.saveSavedServers(
                listOf(SavedServer(FIRST_SERVER, storedSession(FIRST_SERVER, FIRST_PRINCIPAL), firstOwner, emptyList())),
            )
            preferences.putValue(AppPreferencesStore.BUDGET_SERVERS_KEY, """{"budget-1":${quoted(firstOwner)}}""")

            assertTrue(rig.session.switchToSavedServer(rig.session.savedServers.single()))

            assertEquals(FIRST_SERVER, rig.session.apiClient.currentServerUrl)
        }

    @Test
    fun aSwitchOutlivesTheScreenThatStartedIt() =
        runBlocking {
            val (rig, _) = rigWithBudget(withPendingWrite = false)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val caller = launch(start = CoroutineStart.UNDISPATCHED) { rig.session.switchToSavedServer(rig.session.savedServers.single()) }

            caller.cancel()

            withTimeout(5_000) {
                while (rig.session.apiClient.currentServerUrl != SECOND_SERVER ||
                    rig.session.isSwitchingServer
                ) {
                    delay(10)
                }
            }
            assertEquals(listOf(FIRST_SERVER), rig.session.savedServers.map { it.serverUrl })
            assertEquals(SECOND_SERVER, rig.credentials.read()?.let(::serverOf))
        }

    @Test
    fun aSignInThatCantBeSavedLeavesTheFirstServerSignedIn() =
        runBlocking {
            val database = newDatabase()
            val credentials = FlakyStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL))
            val rig = SavedServerRig(database, credentials = credentials)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            credentials.failing = true

            assertFalse(rig.session.switchToSavedServer(rig.session.savedServers.single()))

            assertEquals(uiText(Res.string.session_server_switch_failed), rig.session.serverSwitchError)
            assertEquals(FIRST_SERVER, rig.session.apiClient.currentServerUrl)
            assertEquals(FIRST_SERVER, credentials.read()?.let(::serverOf))
            assertEquals(firstOwner, AppPreferencesStore(database).read()[BUDGET_CACHE_OWNER_KEY])
            assertEquals(listOf(SECOND_SERVER), rig.session.savedServers.map { it.serverUrl })
        }

    @Test
    fun aRestartBeforeTheSignInIsSavedComesBackToTheFirstServer() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = false)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            rig.session.saveSavedServers(
                listOf(second, SavedServer(FIRST_SERVER, storedSession(FIRST_SERVER, FIRST_PRINCIPAL), firstOwner, emptyList())),
            )
            val restarted = SavedServerRig(rig.database, rig.savedStore, rig.credentials).session

            restarted.restoreStoredSession()

            assertEquals(FIRST_SERVER, restarted.apiClient.currentServerUrl)
            assertEquals(listOf(SECOND_SERVER), restarted.savedServers.map { it.serverUrl })
            assertEquals(firstOwner, preferences.read()[BUDGET_CACHE_OWNER_KEY])
            assertEquals(listOf("budget-1"), LocalBudgetRepository(rig.database!!) { 1_000L }.findCachedBudgetIds())
        }

    @Test
    fun aRestartAfterTheSignInIsSavedFinishesTheSwitchWithNothingErased() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = false)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            rig.session.saveSavedServers(
                listOf(second, SavedServer(FIRST_SERVER, storedSession(FIRST_SERVER, FIRST_PRINCIPAL), firstOwner, emptyList())),
            )
            rig.credentials.write(second.session)
            val restarted = SavedServerRig(rig.database, rig.savedStore, rig.credentials).session

            restarted.restoreStoredSession()

            assertEquals(SECOND_SERVER, restarted.apiClient.currentServerUrl)
            assertEquals(listOf(FIRST_SERVER), restarted.savedServers.map { it.serverUrl })
            assertEquals(second.owner, preferences.read()[BUDGET_CACHE_OWNER_KEY])
            assertEquals(mapOf("budget-1" to firstOwner), budgetServers(preferences.read()))
            assertEquals(listOf("budget-1"), LocalBudgetRepository(rig.database!!) { 1_000L }.findCachedBudgetIds())
        }

    @Test
    fun switchesRunOneAtATimeAndKeepEverySignIn() =
        runBlocking {
            val rig = SavedServerRig(newDatabase())
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            rig.addedBudgets = listOf("work")
            rig.session.addServerWithPassword(THIRD_SERVER, "secret", "Phone", emptyMap())
            val (second, third) = rig.session.savedServers

            listOf(second, third, second).map { async { rig.session.switchToSavedServer(it) } }.awaitAll()

            val signedIn = rig.session.apiClient.currentServerUrl
            val all = setOf(FIRST_SERVER, SECOND_SERVER, THIRD_SERVER)
            assertEquals(
                all - signedIn,
                rig.session.savedServers
                    .map { it.serverUrl }
                    .toSet(),
            )
            assertEquals(2, rig.session.savedServers.size)
        }

    @Test
    fun signingInToAnotherServerAfterSigningOutErasesTheUnsavedServersBudgets() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = false)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            rig.session.forgetDeviceLocally()

            val device = rig.session.apiClient.restoreStoredSession(second.session)
            assertTrue(rig.session.acceptAuthenticatedIdentity(device, previousSession = null))

            assertEquals(emptyList(), LocalBudgetRepository(rig.database!!) { 1_000L }.findCachedBudgetIds())
            assertEquals(second.owner, preferences.read()[BUDGET_CACHE_OWNER_KEY])
            assertEquals(emptyList(), rig.session.savedServers)
        }

    @Test
    fun signingInToAnotherServerAfterSigningOutKeepsUnsentChangesAndRefuses() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = true)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            rig.session.forgetDeviceLocally()

            val device = rig.session.apiClient.restoreStoredSession(second.session)
            assertFalse(rig.session.acceptAuthenticatedIdentity(device, previousSession = null))

            assertEquals(uiText(Res.string.session_sign_in_pending_other_account), rig.session.signInError)
            assertEquals(listOf("budget-1"), LocalBudgetRepository(rig.database!!) { 1_000L }.findCachedBudgetIds())
            assertEquals(firstOwner, preferences.read()[BUDGET_CACHE_OWNER_KEY])
        }

    @Test
    fun openingASavedServerWhileSignedOutErasesTheUnsavedServersBudgets() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = false)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            rig.session.forgetDeviceLocally()

            assertTrue(rig.session.switchToSavedServer(second))

            assertEquals(SECOND_SERVER, rig.session.apiClient.currentServerUrl)
            assertEquals(emptyList(), LocalBudgetRepository(rig.database!!) { 1_000L }.findCachedBudgetIds())
            assertEquals(second.owner, preferences.read()[BUDGET_CACHE_OWNER_KEY])
            assertEquals(emptyList(), rig.session.savedServers)
        }

    private suspend fun rigWithBudget(withPendingWrite: Boolean): Pair<SavedServerRig, AppPreferencesStore> {
        val database = newDatabase()
        val rig = SavedServerRig(database)
        val preferences = AppPreferencesStore(database)
        seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite, saveOwner = false)
        return rig to preferences
    }

    private fun edit(operationId: String) =
        LocalWriteRequest(
            operationId = operationId,
            idempotencyKey = "$operationId-key",
            budgetId = "budget-1",
            recordType = "transaction",
            recordId = "txn-1",
            action = LocalWriteAction.UPDATE,
            baseRevision = "revision-1",
            baseSnapshotJson = """{"id":"txn-1","amount":1000,"account":"checking"}""",
            patchJson = """{"amount":1200}""",
            optimisticJson = """{"id":"txn-1","amount":1200,"account":"checking"}""",
            createdAtEpochMs = 1_000L,
        )

    private fun serverOf(session: String): String =
        Regex(""""serverUrl":"([^"]+)"""")
            .find(session)
            ?.groupValues
            ?.get(1)
            .orEmpty()

    private fun quoted(text: String): String = JsonPrimitive(text).toString()
}
