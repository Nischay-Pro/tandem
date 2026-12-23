package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.api.client.setLocalServerUrl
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
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_busy
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_pending
import app.tandemforactual.ui.generated.resources.session_server_switch_failed
import app.tandemforactual.ui.generated.resources.session_server_switch_not_saved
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

private const val LAN_SERVER = "https://lan.example.test"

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
            assertEquals(secondOwner, preferences.read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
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

            assertEquals(Res.string.session_server_switch_blocked_pending, rig.session.serverSwitchError.resource())
            assertEquals("budget-1", rig.session.serverSwitchHeldUpBy)
            assertEquals(FIRST_SERVER, rig.session.apiClient.currentServerUrl)
            assertEquals(listOf(SECOND_SERVER), rig.session.savedServers.map { it.serverUrl })
        }

    @Test
    fun changesWaitingForTheOtherServerDontHoldUpSwitchingBackToIt() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = true)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, second.owner)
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
            assertEquals(firstOwner, AppPreferencesStore(database).read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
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
            assertEquals(firstOwner, preferences.read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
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
            assertEquals(second.owner, preferences.read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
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
            assertEquals(second.owner, preferences.read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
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
            assertEquals(firstOwner, preferences.read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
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
            assertEquals(second.owner, preferences.read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
            assertEquals(emptyList(), rig.session.savedServers)
        }

    @Test
    fun aBrowserSignInAddingAServerFinishesAfterTheAppIsClosedWithTheFirstServerUntouched() =
        runBlocking {
            val (rig, preferences) = rigWithBudget(withPendingWrite = false)
            rig.session.beginAddingServer()
            rig.session.loadActualLoginMethods(SECOND_SERVER, mapOf("X-Gate" to "b"))
            assertTrue(rig.session.startActualOpenIdSignIn(SECOND_SERVER, "Phone") != null)
            val snapshot = rig.session.openIdLoginProofState.saveTransientSnapshot()
            val proof = OpenIdLoginProofState.restoreTransientSnapshot(snapshot, { 1_000L })
            val restarted = SavedServerRig(rig.database, rig.savedStore, rig.credentials, proof = proof)

            restarted.session.restoreStoredSession()
            restarted.session.finishAddingServer()
            assertEquals(mapOf("X-Gate" to "b"), restarted.session.addServerHeaders)
            val outcome = restarted.session.completeOpenIdReturn(FIRST_SERVER, "token", snapshot[2])

            assertEquals(OpenIdReturn.ADDED_SERVER, outcome)
            assertEquals(FIRST_SERVER, restarted.session.apiClient.currentServerUrl)
            assertEquals(FIRST_SERVER, rig.credentials.read()?.let(::serverOf))
            assertEquals(firstOwner, preferences.read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
            assertEquals(listOf("budget-1"), LocalBudgetRepository(rig.database!!) { 1_000L }.findCachedBudgetIds())
            assertEquals(listOf(SECOND_SERVER), restarted.session.savedServers.map { it.serverUrl })
            assertTrue(
                """"X-Gate":"b"""" in
                    restarted.session.savedServers
                        .single()
                        .session,
            )
            assertFalse(restarted.session.addingServer)
            assertNull(decodeSavedServers(rig.savedStore.read()).addingServerHeaders)
            val toSecond = restarted.requests.filter { it.url.host == "second.example.test" }
            assertTrue(toSecond.isNotEmpty() && toSecond.all { it.headers["X-Gate"] == "b" })
            assertEquals(OpenIdReturn.FAILED, restarted.session.completeOpenIdReturn(FIRST_SERVER, "token", snapshot[2]))
        }

    @Test
    fun aSwitchPointsTheAppAtTheNewServerEvenWhenTheScreenHasGone() =
        runBlocking {
            val (rig, _) = rigWithBudget(withPendingWrite = false)
            val switched = mutableListOf<SwitchedServer>()
            rig.session.onServerSwitched = { switched += it }
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val caller = launch(start = CoroutineStart.UNDISPATCHED) { rig.session.switchToSavedServer(rig.session.savedServers.single()) }

            caller.cancel()

            withTimeout(5_000) { while (switched.isEmpty()) delay(10) }
            assertEquals(listOf(SwitchedServer(SECOND_SERVER, "")), switched)
        }

    @Test
    fun aServersLocalAddressNeverReceivesAnotherServersSignIn() =
        runBlocking {
            val database = newDatabase()
            val credentials = FlakyStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL))
            val rig = SavedServerRig(database, credentials = credentials)
            rig.session.apiClient.setLocalServerUrl(LAN_SERVER)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            credentials.failing = true

            assertFalse(rig.session.switchToSavedServer(rig.session.savedServers.single()))
            assertEquals(LAN_SERVER, rig.session.apiClient.localServerAddress)

            credentials.failing = false
            assertTrue(rig.session.switchToSavedServer(rig.session.savedServers.single()))
            rig.requests.clear()
            rig.session.refreshLocalServerRoute()

            assertNull(rig.session.apiClient.localServerAddress)
            assertTrue(rig.requests.none { it.url.host == "lan.example.test" })
            assertTrue(rig.session.switchToSavedServer(rig.session.savedServers.single()))
            assertEquals(LAN_SERVER, rig.session.apiClient.localServerAddress)
        }

    @Test
    fun savedServersThatCantBeReadAreNeverTakenForNone() =
        runBlocking {
            val database = newDatabase()
            val store = UnreadableStore()
            val rig = SavedServerRig(database, savedStore = store)
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, false, saveOwner = false)

            assertFalse(rig.session.loadSavedServers())
            assertEquals(emptySet(), rig.session.budgetsToErase(preferences, "another"))
            assertFalse(rig.session.saveSavedServers(emptyList()))
            assertFalse(rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap()))

            assertEquals(listOf("budget-1"), LocalBudgetRepository(database) { 1_000L }.findCachedBudgetIds())
            assertNull(store.written)
            assertTrue(rig.session.forgetSavedServers())
        }

    @Test
    fun erasingAnUnlockedEncryptedBudgetDuringASwitchDoesntHang() =
        runBlocking {
            val (rig, _) = rigWithBudget(withPendingWrite = false)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            rig.session.bindEncryptedBudgetDatabase("budget-1", newDatabase())
            rig.session.forgetDeviceLocally()

            assertTrue(withTimeout(5_000) { rig.session.switchToSavedServer(second) })

            assertNull(rig.session.boundEncryptedBudgetId)
            assertEquals(emptyList(), LocalBudgetRepository(rig.database!!) { 1_000L }.findCachedBudgetIds())
            withTimeout(5_000) { rig.session.withSynchronizationLock { } }
        }

    @Test
    fun aSwitchGivesUpWhenTheAppStaysBusy() =
        runBlocking {
            val rig = SavedServerRig(newDatabase(), serverSwitchWaitMillis = 50)
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            rig.session.isSavingTransaction = true

            assertFalse(rig.session.switchToSavedServer(rig.session.savedServers.single()))

            assertEquals(uiText(Res.string.session_server_switch_blocked_busy), rig.session.serverSwitchError)
            assertEquals(FIRST_SERVER, rig.session.apiClient.currentServerUrl)
            assertFalse(rig.session.isSwitchingServer)
        }

    @Test
    fun switchingToAServerThatIsNoLongerSavedSaysSo() =
        runBlocking {
            val rig = SavedServerRig(newDatabase())

            assertFalse(rig.session.switchToSavedServer(SavedServer(SECOND_SERVER, "", "owner", emptyList())))

            assertEquals(uiText(Res.string.session_server_switch_not_saved), rig.session.serverSwitchError)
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
