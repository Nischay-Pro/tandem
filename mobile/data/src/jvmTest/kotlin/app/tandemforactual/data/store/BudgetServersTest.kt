package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class BudgetServersTest : BudgetSyncCoordinatorFixtures() {
    @Test
    fun unreadableServerMapsReadAsEmpty() {
        assertEquals(emptyMap(), budgetServers(emptyMap()))
        assertEquals(emptyMap(), budgetServers(mapOf(SERVERS to "")))
        assertEquals(emptyMap(), budgetServers(mapOf(SERVERS to "not json")))
        assertEquals(emptyMap(), budgetServers(mapOf(SERVERS to "[1]")))
        assertEquals(mapOf("a" to "x"), budgetServers(mapOf(SERVERS to """{"a":"x","b":{},"c":null}""")))
    }

    @Test
    fun theEditQueuesOwnEntryIsNeverABudgetEvenWhenAlreadySaved(): Unit =
        runBlocking {
            val ann = serverIdentity("https://a.example", personPrincipal(sharedPrincipal("a.example"), "ann"))
            val ben = serverIdentity("https://a.example", personPrincipal(sharedPrincipal("a.example"), "ben"))
            val database = newDatabase()
            try {
                val store = AppPreferencesStore(database)
                val saved = JsonObject(mapOf("tandem-internal" to JsonPrimitive(ann), "a" to JsonPrimitive(ann)))
                store.putValue(SERVERS, saved.toString())
                store.putValue(ACTIVE, ben)

                assertEquals(mapOf("a" to ann), budgetServers(store.read()))
                assertEquals(mapOf("a" to ann), budgetsOfOtherPeople(store.read()))

                store.claimBudgets(ben, listOf("b"))
                assertFalse("tandem-internal" in store.read()[SERVERS].orEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun aServerIsNamedByItsAddressAndAccount() {
        assertEquals("""{"serverUrl":"https://a.example","principalId":"p"}""", serverIdentity(" https://a.example/ ", "p"))
    }

    @Test
    fun aBudgetBelongsElsewhereOnlyWhenItsServerIsntTheSignedInOne() {
        val preferences = mapOf(ACTIVE to "one", SERVERS to """{"a":"one","b":"two"}""")

        assertFalse(ownedByAnotherServer(preferences, null))
        assertFalse(ownedByAnotherServer(preferences, ""))
        assertFalse(ownedByAnotherServer(preferences, "c"))
        assertFalse(ownedByAnotherServer(preferences, "a"))
        assertTrue(ownedByAnotherServer(preferences, "b"))
        assertTrue(ownedByAnotherServer(preferences - ACTIVE, "a"))
        assertEquals(ReadOnlyReason.OTHER_SERVER, readOnlyReason(preferences + ("selectedBudgetId" to "b")))
        assertEquals(ReadOnlyReason.OTHER_SERVER, readOnlyReason(preferences, "b"))
        assertEquals(ReadOnlyReason.SAMPLE_BUDGET, readOnlyReason(preferences, "demo-1"))
        assertEquals(ReadOnlyReason.LOCKED, readOnlyReason(preferences + ("readOnlyMode" to "true"), "a"))
        assertNull(readOnlyReason(preferences, "a"))
    }

    @Test
    fun claimingKeepsEachBudgetsFirstServer(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val store = AppPreferencesStore(database)
                store.claimBudgets("", listOf("a"))
                store.claimBudgets("one", emptyList())
                assertNull(store.read()[SERVERS])

                store.claimBudgets("one", listOf("a", "demo-1"))
                store.claimBudgets("two", listOf("a", "b"))

                assertEquals(mapOf("a" to "one", "b" to "two"), budgetServers(store.read()))
                store.forgetBudgetServers(listOf("a", "b"))
                assertNull(store.read()[SERVERS])
            } finally {
                database.close()
            }
        }

    @Test
    fun thePreferenceLockRefusesBudgetsFromAnotherServer(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val store = AppPreferencesStore(database)
                val lock = PreferenceWriteLock(database)
                store.putValue(ACTIVE, "one")

                assertTrue(lock.claimForSync("a"))
                assertNull(lock.reasonFor("a"))
                store.putValue(ACTIVE, "two")

                assertFalse(lock.claimForSync("a"))
                assertEquals(ReadOnlyReason.OTHER_SERVER, lock.reasonFor("a"))
                assertEquals(ReadOnlyReason.OTHER_SERVER, lock.serverReasonFor("a"))
                assertFailsWith<BudgetReadOnlyException> { lock.requireWritable("a") }
                assertTrue(UnlockedWriteLock.claimForSync("a"))
                assertNull(UnlockedWriteLock.serverReasonFor("a"))
            } finally {
                database.close()
            }
        }

    @Test
    fun aBudgetFromAnotherServerNeverSyncs(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val store = AppPreferencesStore(database)
                store.putValue(ACTIVE, "two")
                store.claimBudgets("one", listOf(BUDGET))
                val repository = LocalBudgetRepository(database, writeLock = PreferenceWriteLock(database)) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)

                val sync = assertFailsWith<BudgetReadOnlyException> { coordinator.synchronize(BUDGET) }
                val discard = assertFailsWith<BudgetReadOnlyException> { coordinator.discardUncertainWrite(BUDGET, WRITE_OPERATION) }

                assertEquals(ReadOnlyReason.OTHER_SERVER, sync.reason)
                assertEquals(ReadOnlyReason.OTHER_SERVER, discard.reason)
                assertEquals(0, remote.submitCount)
            } finally {
                database.close()
            }
        }

    @Test
    fun aSyncTiesTheBudgetToTheSignedInServer(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val store = AppPreferencesStore(database)
                store.putValue(ACTIVE, "one")
                val repository = LocalBudgetRepository(database, writeLock = PreferenceWriteLock(database)) { 100L }

                BudgetSyncCoordinator(repository, FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))).synchronize(BUDGET)

                assertEquals(mapOf(BUDGET to "one"), budgetServers(store.read()))
                assertEquals(setOf(BUDGET), repository.localBudgetIds())
            } finally {
                database.close()
            }
        }

    @Test
    fun operationsFollowTheirOwnBudgetsLock(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val store = AppPreferencesStore(database)
                store.putValue(ACTIVE, "two")
                store.claimBudgets("one", listOf(BUDGET))
                val repository = LocalBudgetRepository(database, writeLock = PreferenceWriteLock(database)) { 100L }
                val unlocked = LocalBudgetRepository(database, writeLock = UnlockedWriteLock) { 100L }
                unlocked.applyFullSnapshot(BUDGET, GENERATION, "1", null, listOf(transaction()))
                unlocked.enqueueWrite(updateRequest())

                assertEquals(setOf(BUDGET), repository.budgetsWithUnresolvedWrites())
                assertFalse(repository.canSendOperation(WRITE_OPERATION))
                assertTrue(repository.canSendOperation("missing"))
                assertFailsWith<BudgetReadOnlyException> { repository.requireWritableOperation(WRITE_OPERATION) }
                repository.requireWritableOperation("missing")
                store.putValue("readOnlyMode", "true")
                assertFalse(repository.canSendOperation("missing"))
                assertFailsWith<BudgetReadOnlyException> { repository.requireWritableOperation("missing") }
            } finally {
                database.close()
            }
        }

    @Test
    fun updatingAPreferenceWritesOrRemovesIt(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val store = AppPreferencesStore(database)
                store.update("internal:test") { previous -> "${previous.orEmpty()}a" }
                store.update("internal:test") { previous -> "${previous.orEmpty()}b" }
                assertEquals("ab", store.read()["internal:test"])
                store.update("internal:test") { null }
                assertNull(store.read()["internal:test"])
            } finally {
                database.close()
            }
        }

    private companion object {
        const val SERVERS = AppPreferencesStore.BUDGET_SERVERS_KEY
        const val ACTIVE = AppPreferencesStore.ACTIVE_SERVER_KEY
    }
}
