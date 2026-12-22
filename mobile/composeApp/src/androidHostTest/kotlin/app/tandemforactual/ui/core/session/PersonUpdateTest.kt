package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.PRIVATE
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.hasUnresolvedWrites
import app.tandemforactual.data.store.serverIdentity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Opening the app after an update from a version that didn't record who saved a budget. */
@RunWith(RobolectricTestRunner::class)
class PersonUpdateTest {
    private val signedInBefore = storedSession(PEOPLE_SERVER, anyonePrincipal)

    @Test
    fun aPasswordServerKeepsItsBudgetAndWaitingEditsUnderTheSameOwner() =
        runBlocking {
            val rig = PeopleRig(savedSession = signedInBefore)
            rig.server.openId = false
            rig.updateFromOlderVersion(withPendingWrite = true)
            assertEquals(listOf("budget-1"), rig.shownBudgets())

            rig.session.loadBudgets()

            assertEquals(anyone, rig.activeOwner())
            assertEquals(anyone, rig.savedOwner())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertTrue(rig.repository.hasUnresolvedWrites())
            assertTrue(assertNotNull(rig.session.authenticatedDevice).personConfirmed)
            assertTrue("\"personConfirmed\":true" in assertNotNull(rig.credentials.read()))
        }

    @Test
    fun theOnlyPersonOnAnOpenIdServerKeepsEverything() =
        runBlocking {
            val rig = PeopleRig(savedSession = signedInBefore)
            rig.server.people = setOf(ANA)
            rig.server.access = mapOf("budget-1" to setOf(PASSWORD_ACCOUNT))
            rig.server.admins = setOf(ANA)
            rig.updateFromOlderVersion(withPendingWrite = true)

            rig.session.loadBudgets()

            assertKeptByAna(rig)
        }

    @Test
    fun theMainPersonKeepsABudgetMadeBeforeOpenIdOnceASecondPersonJoined() =
        runBlocking {
            for (users in listOf(setOf(PASSWORD_ACCOUNT), setOf(PASSWORD_ACCOUNT, BEN))) {
                for (readable in listOf(true, false)) {
                    val rig = PeopleRig(savedSession = signedInBefore)
                    rig.server.directoryReadable = readable
                    rig.server.access = mapOf("budget-1" to users)
                    rig.server.admins = setOf(ANA)
                    rig.updateFromOlderVersion(withPendingWrite = true)

                    rig.session.loadBudgets()

                    assertKeptByAna(rig)
                }
            }
        }

    @Test
    fun aPasswordSignInKeepsItsBudgetOnAServerThatStillHasOpenIdSetUp() =
        runBlocking {
            val rig = PeopleRig(savedSession = signedInBefore)
            rig.server.savedTokenOf = PASSWORD_ACCOUNT
            rig.server.admins = setOf(PASSWORD_ACCOUNT)
            rig.updateFromOlderVersion(withPendingWrite = true)

            rig.session.loadBudgets()

            assertEquals(ownerOf(PASSWORD_ACCOUNT), rig.savedOwner())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertEquals(emptyList(), rig.session.heldBudgets)
        }

    @Test
    fun aSharedBudgetMadeSinceTheLastSignInStaysOpen() =
        runBlocking {
            val rig = PeopleRig(savedSession = signedInBefore.replace("[\"budget-1\"]", "[]"))
            rig.server.access = mapOf("budget-1" to setOf(BEN, ANA))
            rig.updateFromOlderVersion(withPendingWrite = true)

            rig.session.loadBudgets()

            assertKeptByAna(rig)
        }

    @Test
    fun aBudgetTheServerDroppedStaysWithTheSameSavedSignIn() =
        runBlocking {
            val rig = PeopleRig(savedSession = signedInBefore)
            rig.server.access = emptyMap()
            rig.updateFromOlderVersion(withPendingWrite = true)

            rig.session.loadBudgets()

            assertEquals(ownerOf(ANA), rig.savedOwner())
        }

    @Test
    fun anotherPersonsBudgetAnAdminOnlySeesIsClosedAndAskedAbout() =
        runBlocking {
            val rig = PeopleRig(savedSession = signedInBefore)
            rig.server.access = mapOf("budget-1" to setOf(BEN))
            rig.server.admins = setOf(ANA)
            var cleared = 0
            rig.session.onOwnerChanged = { cleared += 1 }
            rig.updateFromOlderVersion(withPendingWrite = false)

            rig.session.loadBudgets()

            assertEquals(anyone, rig.savedOwner())
            assertEquals(emptyList(), rig.shownBudgets())
            assertTrue(rig.onlyHeldBudget().ownerUnknown)
            assertEquals(1, cleared)
        }

    @Test
    fun aBudgetNobodyOwnsIsNeverTakenByWhoeverSignsInFirst() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.access = mapOf("budget-1" to setOf(PASSWORD_ACCOUNT, BEN))
            rig.saveBudget(anyone, withPendingWrite = false)

            rig.signIn(BEN)

            assertEquals(anyone, rig.savedOwner())
            assertTrue(rig.onlyHeldBudget().ownerUnknown)
        }

    @Test
    fun aSharedBudgetWithPlansSavedOnlyHereIsAskedAbout() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            rig.saveBudget(anyone, withPendingWrite = false)
            PlanningStore(rig.database.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                .put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))

            rig.signIn(BEN)

            assertEquals(anyone, rig.savedOwner())
            assertTrue(rig.onlyHeldBudget().ownerUnknown)
        }

    @Test
    fun aSharedBudgetNeverPassesAPrivatePlanToAnotherPerson() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            rig.saveBudget(anyone, withPendingWrite = false)
            PlanningStore(rig.database.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                .put("goal-1", SavingsGoal.TYPE, JsonObject(mapOf(PRIVATE to JsonPrimitive(true))))
            assertEquals(emptyList(), rig.database.planningRecordDao().pendingMessages("budget-1"))

            rig.signIn(BEN)

            assertEquals(anyone, rig.savedOwner())
            assertTrue(rig.onlyHeldBudget().ownerUnknown)
            assertEquals(emptyList(), rig.session.budgets)
            assertEquals(emptyList(), rig.shownBudgets())
            assertFalse(rig.session.mayShowBudget("budget-1"))
        }

    @Test
    fun aSharedBudgetWithALockedCopyIsAskedAbout() =
        runBlocking {
            val rig = PeopleRig(vault = LockedVault)
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            rig.saveBudget(anyone, withPendingWrite = false)

            rig.signIn(BEN)

            assertEquals(anyone, rig.savedOwner())
        }

    @Test
    fun aPersonTheServerNoLongerKnowsIsNeverReplacedWithoutAsking() =
        runBlocking {
            for (people in listOf(setOf(ANA), setOf(ANA, BEN))) {
                val rig = PeopleRig()
                rig.server.people = people
                rig.saveBudget(ownerOf("removed"), withPendingWrite = true)

                rig.signIn(ANA)

                assertEquals(ownerOf("removed"), rig.savedOwner())
                val held = rig.onlyHeldBudget()
                assertTrue(held.ownerUnknown)
                rig.session.claimHeldBudget(held)
                assertKeptByAna(rig)
            }
        }

    @Test
    fun aPersonStaysNamedWhileTheUserDirectoryCantBeRead() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.directoryReadable = false
            rig.saveBudget(ownerOf("removed"), withPendingWrite = true)

            rig.signIn(ANA)

            assertFalse(rig.onlyHeldBudget().ownerUnknown)
        }

    @Test
    fun withoutAnAnswerFromTheServerNothingChangesHandsAndNothingIsSent() =
        runBlocking {
            val rig = PeopleRig(savedSession = signedInBefore)
            rig.server.answers = false
            rig.updateFromOlderVersion(withPendingWrite = true)

            rig.session.loadBudgets()
            assertNull(rig.session.synchronize("budget-1", null))

            assertNotNull(rig.session.budgetError)
            assertNotNull(rig.session.syncError)
            assertEquals(anyone, rig.savedOwner())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertFalse("/sync/sync" in rig.server.paths)
        }

    @Test
    fun aSignInThatChangesDuringTheCheckGetsNothingOfTheFirstPersons() =
        runBlocking {
            val rig = PeopleRig(savedSession = signedInBefore)
            rig.updateFromOlderVersion(withPendingWrite = true)
            val before = assertNotNull(rig.session.authenticatedDevice)
            rig.server.onRequest = { path ->
                if (path == "/admin/users/") rig.session.authenticatedDevice = before.copy(deviceId = "someone-else")
            }

            rig.session.confirmPerson()

            assertEquals(anyone, rig.activeOwner())
            assertEquals(anyone, rig.savedOwner())
            assertEquals(signedInBefore, rig.credentials.read())
        }

    @Test
    fun aBudgetNobodyCanOpenAnyMoreDoesntHoldUpErasing() =
        runBlocking {
            for (owner in listOf(anyone, ownerOf("removed"))) {
                val rig = PeopleRig()
                rig.saveBudget(owner, withPendingWrite = true)
                rig.server.access = emptyMap()

                rig.signIn(BEN)

                assertEquals(emptyList(), rig.session.heldBudgets)
                assertEquals(setOf("budget-1"), rig.session.abandonedBudgetIds)
                assertTrue(rig.session.hasUnsentChanges(rig.session.abandonedBudgetIds))
                assertNull(rig.session.signOutBlocker())
                assertTrue(rig.session.signOutAndClearLocalData())
                assertFalse(rig.repository.hasUnresolvedWrites())
            }
        }

    @Test
    fun aServerSavedAtAnotherAddressIsNeverMixedIn() =
        runBlocking {
            val rig = PeopleRig()
            rig.preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, ownerOf(ANA))
            rig.saveBudget(serverIdentity("https://other.example.test", "actual:other.example.test"), withPendingWrite = false)

            assertEquals(emptySet(), rig.session.budgetsKeptForOthers())
            assertFalse(rig.session.mayShowBudget("budget-1"))
        }

    private suspend fun assertKeptByAna(rig: PeopleRig) {
        assertEquals(ownerOf(ANA), rig.activeOwner())
        assertEquals(ownerOf(ANA), rig.savedOwner())
        assertEquals(listOf("budget-1"), rig.shownBudgets())
        assertEquals(emptyList(), rig.session.heldBudgets)
        assertTrue(rig.repository.hasUnresolvedWrites())
    }
}
