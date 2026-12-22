package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.api.client.storedSessionIsActive
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.clearAllLocalData
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.hasUnresolvedWrites
import app.tandemforactual.data.store.personPrincipal
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.passOverBudgetElsewhere
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_other_person
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PersonBudgetsTest {
    @Test
    fun aSecondPersonNeverSeesTheFirstOnesBudgetAndTheFirstGetsItBackWithItsEdits() =
        runBlocking {
            val rig = PeopleRig()
            assertTrue(rig.signIn(ANA))
            rig.saveBudget(ownerOf(ANA), withPendingWrite = true)
            rig.session.forgetDeviceLocally()

            assertTrue(rig.signIn(BEN))

            assertEquals(emptyList(), rig.shownBudgets())
            assertEquals(emptyList(), rig.session.budgets)
            assertFalse(rig.session.hasCachedBudgetSnapshot("budget-1"))
            rig.session.loadLocalRecords("budget-1")
            assertTrue(rig.session.transactionRecords.isEmpty())
            assertTrue(rig.session.pendingWrites.isEmpty())
            assertEquals(ReadOnlyReason.OTHER_SERVER, PreferenceWriteLock(rig.database).reasonFor("budget-1"))
            assertNull(sharedBudgetId(rig.preferences.read() + ("selectedBudgetId" to "budget-1")))
            assertNull(rig.session.synchronize("budget-1", null))
            assertFalse("/sync/sync" in rig.server.paths)
            assertTrue(rig.repository.hasUnresolvedWrites())

            rig.session.forgetDeviceLocally()
            assertTrue(rig.signIn(ANA, token = "token-ana-again"))

            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertNull(PreferenceWriteLock(rig.database).reasonFor("budget-1"))
            assertTrue(rig.repository.hasUnresolvedWrites())
        }

    @Test
    fun theFirstPersonsListIsGoneBeforeTheSecondOnesLoads() =
        runBlocking {
            val rig = PeopleRig()
            rig.signIn(ANA)
            assertEquals(listOf("budget-1"), rig.session.budgets.map { it.budgetId })
            val ben = storedSession(PEOPLE_SERVER, personPrincipal(anyonePrincipal, BEN))

            assertTrue(rig.session.acceptAuthenticatedIdentity(rig.session.apiClient.restoreStoredSession(ben), null))

            assertEquals(emptyList(), rig.session.budgets)
        }

    @Test
    fun aBudgetBothCanOpenStaysClosedForTheSecondUntilTheFirstRemovesItHere() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            rig.signIn(ANA)
            rig.saveBudget(ownerOf(ANA), withPendingWrite = false)
            rig.session.forgetDeviceLocally()
            rig.signIn(BEN)

            val held = rig.session.heldBudgets.single()
            assertEquals("budget-1" to false, held.budget.budgetId to held.ownerUnknown)
            assertEquals(emptyList(), rig.session.budgets)
            rig.session.claimHeldBudget(held)
            assertEquals(ownerOf(ANA), rig.savedOwner())

            rig.session.forgetDeviceLocally()
            assertEquals(emptyList(), rig.session.heldBudgets)
            rig.signIn(ANA)
            assertNull(rig.session.removeBudgetFromDevice("budget-1", vault = null))
            rig.session.forgetDeviceLocally()
            rig.signIn(BEN)

            assertEquals(listOf("budget-1"), rig.session.budgets.map { it.budgetId })
            assertEquals(emptyList(), rig.session.heldBudgets)
        }

    @Test
    fun anUpdatedAppKeepsTheBudgetsOfWhoeverWasSignedIn() =
        runBlocking {
            val rig = PeopleRig(savedSession = storedSession(PEOPLE_SERVER, anyonePrincipal))
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            rig.preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, anyone)
            rig.saveBudget(anyone, withPendingWrite = true)
            rig.session.restoreStoredSession()
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertFalse(storedSessionIsActive(assertNotNull(rig.credentials.read()), rig.preferences.read()))

            rig.session.loadBudgets()

            assertEquals(ownerOf(ANA), rig.preferences.read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
            assertEquals(ownerOf(ANA), rig.savedOwner())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertTrue(rig.repository.hasUnresolvedWrites())
            assertTrue(storedSessionIsActive(assertNotNull(rig.credentials.read()), rig.preferences.read()))
        }

    @Test
    fun aBudgetTheServerDroppedStaysWithTheSameSavedSignIn() =
        runBlocking {
            val rig = PeopleRig(savedSession = storedSession(PEOPLE_SERVER, anyonePrincipal))
            rig.server.access = emptyMap()
            rig.preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, anyone)
            rig.saveBudget(anyone, withPendingWrite = true)
            rig.session.restoreStoredSession()

            rig.session.loadBudgets()

            assertEquals(ownerOf(ANA), rig.savedOwner())
        }

    @Test
    fun withoutAnAnswerFromTheServerNothingChangesHandsAndNothingIsSent() =
        runBlocking {
            val rig = PeopleRig(savedSession = storedSession(PEOPLE_SERVER, anyonePrincipal))
            rig.server.answers = false
            rig.preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, anyone)
            rig.saveBudget(anyone, withPendingWrite = true)
            rig.session.restoreStoredSession()

            rig.session.loadBudgets()
            assertNull(rig.session.synchronize("budget-1", null))

            assertNotNull(rig.session.budgetError)
            assertNotNull(rig.session.syncError)
            assertEquals(anyone, rig.savedOwner())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertFalse("/sync/sync" in rig.server.paths)
        }

    @Test
    fun anUnnamedBudgetWaitsForSomeoneTheServerLetsOpenIt() =
        runBlocking {
            val rig = PeopleRig()
            rig.saveBudget(anyone, withPendingWrite = true)

            rig.signIn(BEN)
            assertEquals(anyone, rig.savedOwner())
            assertEquals(emptyList(), rig.shownBudgets())
            assertEquals(emptyList(), rig.session.heldBudgets)

            rig.session.forgetDeviceLocally()
            rig.signIn(ANA)
            assertEquals(ownerOf(ANA), rig.savedOwner())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
        }

    @Test
    fun anUnnamedSharedBudgetWithWaitingEditsIsAskedAbout() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            rig.saveBudget(anyone, withPendingWrite = true)

            rig.signIn(BEN)
            val held = rig.session.heldBudgets.single()
            assertTrue(held.ownerUnknown)
            assertEquals(anyone, rig.savedOwner())

            rig.session.claimHeldBudget(held)

            assertEquals(ownerOf(BEN), rig.savedOwner())
            assertEquals(listOf("budget-1"), rig.session.budgets.map { it.budgetId })
            assertEquals(emptyList(), rig.session.heldBudgets)
            assertTrue(rig.repository.hasUnresolvedWrites())
        }

    @Test
    fun anUnnamedSharedBudgetWithNothingWaitingIsTakenOver() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            rig.saveBudget(anyone, withPendingWrite = false)

            rig.signIn(BEN)

            assertEquals(ownerOf(BEN), rig.savedOwner())
        }

    @Test
    fun anAdminDoesntTakeOverABudgetTheyOnlySeeAsAdmin() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.admins = setOf(BEN)
            rig.saveBudget(anyone, withPendingWrite = false)

            rig.signIn(BEN)

            assertEquals(anyone, rig.savedOwner())
            assertEquals(
                listOf(true),
                rig.session.heldBudgets.map { it.ownerUnknown },
            )
        }

    @Test
    fun theOnlyPersonOnTheServerKeepsEveryUnnamedBudget() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.people = setOf(ANA)
            rig.server.access = emptyMap()
            rig.saveBudget(anyone, withPendingWrite = true)

            rig.signIn(ANA)

            assertEquals(ownerOf(ANA), rig.savedOwner())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
        }

    @Test
    fun anApiKeyKeepsItsOwnBudgetsAndIsAskedAboutOthers() =
        runBlocking {
            val rig = PeopleRig()
            rig.saveBudget(anyone, withPendingWrite = false)

            rig.signIn(ANA, token = "actual_one")
            val held = rig.session.heldBudgets.single()
            assertTrue(held.ownerUnknown)
            rig.session.claimHeldBudget(held)
            assertEquals(listOf("budget-1"), rig.shownBudgets())

            rig.session.forgetDeviceLocally()
            rig.signIn(ANA, token = "actual_two")
            assertEquals(emptyList(), rig.shownBudgets())

            rig.session.forgetDeviceLocally()
            rig.signIn(ANA, token = "actual_one")
            assertEquals(listOf("budget-1"), rig.shownBudgets())
        }

    @Test
    fun aServerWithoutSeparatePeopleShowsEveryBudgetOfThatServer() =
        runBlocking {
            val rig = PeopleRig()
            rig.signIn(ANA)
            rig.saveBudget(ownerOf(ANA), withPendingWrite = true)
            rig.session.forgetDeviceLocally()
            rig.server.openId = false

            assertTrue(rig.session.signInWithPassword(PEOPLE_SERVER, "secret", "Phone"))

            assertEquals(anyone, rig.savedOwner())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertTrue(rig.repository.hasUnresolvedWrites())

            rig.session.forgetDeviceLocally()
            rig.server.openId = true
            rig.server.people = setOf(ANA)
            rig.signIn(ANA)
            assertEquals(ownerOf(ANA), rig.savedOwner())
        }

    @Test
    fun erasingTheDeviceWaitsForSomeoneElsesEditsThenTakesTheirCopiesToo() =
        runBlocking {
            val rig = PeopleRig()
            rig.signIn(ANA)
            rig.saveBudget(ownerOf(ANA), withPendingWrite = true)
            rig.session.forgetDeviceLocally()
            rig.signIn(BEN)

            assertEquals(uiText(Res.string.session_sign_out_blocked_other_person), rig.session.signOutBlocker())
            assertFalse(rig.session.signOutAndClearLocalData())
            assertTrue(rig.repository.hasUnresolvedWrites())

            rig.repository.clearAllLocalData()
            rig.saveBudget(ownerOf(ANA), withPendingWrite = false)
            assertNull(rig.session.signOutBlocker())
            assertEquals(setOf("budget-1"), rig.session.budgetsKeptForOthers())
            assertTrue(rig.session.signOutAndClearLocalData())
            assertEquals(emptyList(), rig.repository.findCachedBudgetIds())
            assertEquals(emptyMap(), rig.session.budgetServerMap())
        }

    @Test
    fun someoneElsesWaitingBudgetEditsDontHoldUpThisPersons() =
        runBlocking {
            val rig = PeopleRig()
            rig.preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, ownerOf(BEN))
            rig.saveBudget(ownerOf(ANA), withPendingWrite = false)
            val queue = rig.session.budgetQueue
            val theirs = queuedNote("theirs", "budget-1")
            val locked = queuedNote("locked", "budget-2", encrypted = true)
            val mine = queuedNote("mine", "budget-3")
            queue.budgetReorderQueueState = BudgetReorderQueueState(moves = listOf(theirs, locked))
            assertFalse(queue.passOverBudgetElsewhere("budget-1"))

            queue.budgetReorderQueueState = BudgetReorderQueueState(moves = listOf(theirs, locked, mine))
            assertTrue(queue.passOverBudgetElsewhere("budget-1"))

            assertEquals(listOf(mine, theirs, locked), queue.budgetReorderQueue.moves)
            assertFalse(queue.passOverBudgetElsewhere("budget-3"))
        }

    private fun queuedNote(
        id: String,
        budgetId: String,
        encrypted: Boolean = false,
    ) = QueuedBudgetReorder(
        budgetId = budgetId,
        scopeId = "notes",
        kind = BudgetReorderKind.SET_CATEGORY_NOTE,
        itemId = id,
        targetId = null,
        desiredOrder = emptyList(),
        encryptionPassword = null,
        requiresEncryptionPassword = encrypted,
        operationId = id,
    )
}
