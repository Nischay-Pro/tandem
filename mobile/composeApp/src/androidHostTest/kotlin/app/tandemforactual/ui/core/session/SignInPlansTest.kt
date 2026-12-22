package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.setLocalServerUrl
import app.tandemforactual.data.planning.PRIVATE
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.UnsyncedPlanningRecord
import app.tandemforactual.data.planning.deviceOnlyPlanningRecords
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.localBudgetIds
import app.tandemforactual.data.store.personPrincipal
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.data.store.sharedPrincipal
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_in_pending_other_account
import java.util.Collections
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

private const val NEW_ADDRESS = "https://new.example.test"

@RunWith(RobolectricTestRunner::class)
class SignInPlansTest {
    private val goal = UnsyncedPlanningRecord("budget-1", SavingsGoal.TYPE)

    private fun newOwnerOf(person: String) = serverIdentity(NEW_ADDRESS, personPrincipal(sharedPrincipal("new.example.test"), person))

    private suspend fun savePlan(
        rig: PeopleRig,
        keepPrivate: Boolean = false,
    ) {
        val body = if (keepPrivate) mapOf(PRIVATE to JsonPrimitive(true)) else emptyMap()
        PlanningStore(rig.database.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
            .put("goal-1", SavingsGoal.TYPE, JsonObject(body))
    }

    private suspend fun plansIn(rig: PeopleRig) = rig.database.planningRecordDao().deviceOnlyPlanningRecords()

    /** Ana, signed in at the old address with `budget-1` saved here. */
    private suspend fun anasRig(
        vault: EncryptedBudgetVault? = null,
        withPendingWrite: Boolean = false,
    ): PeopleRig {
        val rig = PeopleRig(vault = vault)
        assertTrue(rig.signIn(ANA))
        rig.saveBudget(ownerOf(ANA), withPendingWrite)
        return rig
    }

    private suspend fun signInAtNewAddress(
        rig: PeopleRig,
        person: String = ANA,
    ): Boolean = rig.session.signInWithApiKey(NEW_ADDRESS, "token-$person")

    @Test
    fun cancellingLeavesTheSignInTheBudgetAndThePlansAsTheyWere() =
        runBlocking {
            val rig = anasRig()
            savePlan(rig)
            val credential = rig.credentials.read()

            assertFalse(signInAtNewAddress(rig))

            val atRisk = assertNotNull(rig.session.signInQuestion).atRisk
            assertEquals(NEW_ADDRESS, atRisk.serverUrl)
            assertEquals(listOf(goal), atRisk.plans)
            assertEquals(emptySet(), atRisk.lockedBudgetIds + atRisk.hiddenBudgetIds)
            assertNull(rig.session.signInError)

            rig.session.declineSignIn()

            assertNull(rig.session.signInQuestion)
            assertEquals(PEOPLE_SERVER, rig.session.apiClient.currentServerUrl)
            assertEquals(ownerOf(ANA), rig.activeOwner())
            assertEquals(credential, rig.credentials.read())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertEquals(listOf(goal), plansIn(rig))
        }

    @Test
    fun continuingSignsInAndErasesWhatWasAskedAbout() =
        runBlocking {
            val rig = anasRig()
            savePlan(rig)
            assertFalse(signInAtNewAddress(rig))

            assertTrue(rig.session.continueSignIn())

            assertNull(rig.session.signInQuestion)
            assertEquals(NEW_ADDRESS, rig.session.apiClient.currentServerUrl)
            assertEquals(newOwnerOf(ANA), rig.activeOwner())
            assertEquals(emptyList(), rig.repository.findCachedBudgetIds())
            assertEquals(emptyList(), plansIn(rig))
            assertFalse(rig.session.continueSignIn())
        }

    @Test
    fun aBrowserSignInAsksToo() =
        runBlocking {
            val rig = anasRig()
            savePlan(rig)
            val proof = rig.session.openIdLoginProofState.begin(NEW_ADDRESS)

            assertEquals(OpenIdReturn.FAILED, rig.session.completeOpenIdReturn(NEW_ADDRESS, "token-ana", proof.callbackState))

            assertNotNull(rig.session.signInQuestion)
            assertEquals(listOf(goal), plansIn(rig))
            assertTrue(rig.session.continueSignIn())
            assertEquals(newOwnerOf(ANA), rig.activeOwner())
        }

    @Test
    fun withNoPlansOrOnlySyncedOnesNothingIsAsked() =
        runBlocking {
            for (synced in listOf(false, true)) {
                val rig = anasRig()
                if (synced) {
                    savePlan(rig)
                    markPlansSent(rig)
                }

                assertTrue(signInAtNewAddress(rig))

                assertNull(rig.session.signInQuestion)
                assertEquals(emptyList(), rig.repository.findCachedBudgetIds())
            }
        }

    @Test
    fun aPrivatePlanIsAskedAboutEvenWhenEverythingElseSynced() =
        runBlocking {
            val rig = anasRig()
            savePlan(rig, keepPrivate = true)
            markPlansSent(rig)

            assertFalse(signInAtNewAddress(rig))

            assertEquals(
                listOf(goal),
                rig.session.signInQuestion
                    ?.atRisk
                    ?.plans,
            )
        }

    @Test
    fun signingBackInAtTheSameAddressAsksNothingAndKeepsThePlans() =
        runBlocking {
            val rig = anasRig()
            savePlan(rig)
            rig.session.forgetDeviceLocally()

            assertTrue(rig.signIn(ANA))

            assertNull(rig.session.signInQuestion)
            assertEquals(listOf(goal), plansIn(rig))
        }

    @Test
    fun someoneElseLearnsNeitherWhichBudgetsNorWhichPlans() =
        runBlocking {
            for (signedOut in listOf(false, true)) {
                val rig = anasRig()
                savePlan(rig)
                if (signedOut) rig.session.forgetDeviceLocally()

                assertFalse(signInAtNewAddress(rig, BEN))

                val atRisk = assertNotNull(rig.session.signInQuestion).atRisk
                assertEquals(emptyList(), atRisk.plans)
                assertEquals(setOf("budget-1"), atRisk.hiddenBudgetIds)
                rig.session.declineSignIn()
                assertEquals(listOf(goal), plansIn(rig))
                assertEquals(if (signedOut) emptyList() else listOf("budget-1"), rig.shownBudgets())
            }
        }

    @Test
    fun aFailedSignInErasesNothingBeforeOrAfterTheQuestion() =
        runBlocking {
            val rig = anasRig()
            savePlan(rig)
            rig.server.signInsWork = false
            assertFalse(signInAtNewAddress(rig))
            assertNull(rig.session.signInQuestion)
            rig.server.signInsWork = true
            assertFalse(signInAtNewAddress(rig))
            assertNotNull(rig.session.signInQuestion)
            rig.server.signInsWork = false

            assertFalse(rig.session.continueSignIn())

            assertNotNull(rig.session.signInError)
            assertNull(rig.session.signInQuestion)
            assertEquals(PEOPLE_SERVER, rig.session.apiClient.currentServerUrl)
            assertEquals(ownerOf(ANA), rig.activeOwner())
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertEquals(listOf(goal), plansIn(rig))
        }

    @Test
    fun aFailedSignInWhileSignedOutKeepsTheSavedBudgetsInTheList() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.openId = false
            assertTrue(rig.session.signInWithPassword(PEOPLE_SERVER, "secret", "Phone"))
            rig.saveBudget(anyone, withPendingWrite = false)
            savePlan(rig)
            rig.session.forgetDeviceLocally()
            assertFalse(rig.session.signInWithPassword(NEW_ADDRESS, "secret", "Phone"))
            assertEquals(listOf(goal), rig.session.signInQuestion?.plans())
            rig.server.signInsWork = false

            assertFalse(rig.session.continueSignIn())

            assertNotNull(rig.session.signInError)
            assertFalse(rig.session.isAuthenticated)
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertEquals(listOf(goal), plansIn(rig))
        }

    @Test
    fun theQuestionPutsThePreviousServersLocalAddressBackInUse() =
        runBlocking {
            val lanServer = "https://lan.example.test"
            val database = newDatabase()
            val rig = SavedServerRig(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, rig.preferences(), withPendingWrite = false, saveOwner = false)
            PlanningStore(database.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                .put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
            rig.session.apiClient.setLocalServerUrl(lanServer)
            assertEquals("", rig.session.localServerAddress)

            assertFalse(rig.session.signInWithPassword(SECOND_SERVER, "secret", "Phone"))

            assertNotNull(rig.session.signInQuestion)
            assertEquals(FIRST_SERVER, rig.session.apiClient.currentServerUrl)
            assertEquals(lanServer, rig.session.localServerAddress)
        }

    @Test
    fun theQuestionWaitsUntilThePreviousSignInHasSettled() =
        runBlocking {
            val rig = anasRig()
            savePlan(rig)
            val lanServer = "https://lan.example.test"
            rig.session.apiClient.setLocalServerUrl(lanServer)
            val askedDuringTheCheck = Collections.synchronizedList(mutableListOf<Boolean>())
            rig.server.onRequest = {
                if (rig.session.localServerAddress == lanServer) askedDuringTheCheck += rig.session.signInQuestion != null
            }

            assertFalse(signInAtNewAddress(rig))

            assertNotNull(rig.session.signInQuestion)
            assertTrue(askedDuringTheCheck.isNotEmpty())
            assertFalse(true in askedDuringTheCheck)
        }

    @Test
    fun deletingABudgetFromTheServerTakesItsPlansAndTheirKey() =
        runBlocking {
            val database = newDatabase()
            val repository = LocalBudgetRepository(database) { 1_000L }
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(repository, preferences, withPendingWrite = false, saveOwner = false)
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val session =
                TandemMobileSession(
                    TandemApiClient(http = fakeServer(listOf("budget-1"))),
                    database,
                    { 1_000L },
                    memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                )
            session.restoreStoredSession()
            for (budgetId in listOf("budget-1", "budget-2")) {
                PlanningStore(database.planningRecordDao(), budgetId, session.planning.keyring.cipherFor(budgetId)) { 1L }
                    .put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
            }

            assertNull(session.deleteBudgetFromServer("budget-1", null))

            assertEquals(emptyList(), database.planningRecordDao().all("budget-1"))
            assertEquals(emptyList(), database.planningRecordDao().allMessages("budget-1"))
            assertNull(session.planning.keyring.existingKey("budget-1"))
            assertEquals(setOf("budget-2"), repository.localBudgetIds())
            assertNotNull(session.planning.keyring.existingKey("budget-2"))
            Unit
        }

    @Test
    fun bothWarningsShowWhenTheCheckFails() =
        runBlocking {
            val unreadable =
                object : EncryptedBudgetVault by LockedVault {
                    override fun hasStore(budgetId: String): Boolean = error("Storage unavailable")
                }
            val session = PeopleRig(vault = unreadable).session

            val loss = session.planLossFor("budget-1")

            assertTrue(loss.plans && loss.locked)
            assertTrue(session.hasLockedCopies("budget-1"))
        }

    @Test
    fun waitingEditsStillRefuseTheSignInBeforeAnyQuestion() =
        runBlocking {
            val rig = anasRig(withPendingWrite = true)
            savePlan(rig)

            assertFalse(signInAtNewAddress(rig))

            assertNull(rig.session.signInQuestion)
            assertEquals(uiText(Res.string.session_sign_in_pending_other_account), rig.session.signInError)
        }

    @Test
    fun aLockedEncryptedCopyIsAskedAboutBecauseItCantBeChecked() =
        runBlocking {
            val rig = anasRig(vault = LockedVault)

            assertFalse(signInAtNewAddress(rig))

            assertEquals(
                setOf("budget-1"),
                rig.session.signInQuestion
                    ?.atRisk
                    ?.lockedBudgetIds,
            )
            assertTrue(rig.session.continueSignIn())
        }

    @Test
    fun aVaultSetAsideIsAskedAboutEvenWithNoOtherEncryptedCopy() =
        runBlocking {
            val onlySetAside =
                object : EncryptedBudgetVault by LockedVault {
                    override val setAsideBudgetIds = setOf("budget-1")

                    override fun hasStore(budgetId: String) = false
                }
            val rig = anasRig(vault = onlySetAside)

            assertTrue(rig.session.planLossFor("budget-1").locked)
            assertFalse(signInAtNewAddress(rig))

            assertEquals(
                setOf("budget-1"),
                rig.session.signInQuestion
                    ?.atRisk
                    ?.lockedBudgetIds,
            )
        }

    @Test
    fun aSavedSignInToAnotherAddressAsksWhenTheAppStarts() =
        runBlocking {
            val principal = personPrincipal(sharedPrincipal("new.example.test"), ANA)
            val rig = PeopleRig(savedSession = storedSession(NEW_ADDRESS, principal))
            rig.preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, ownerOf(ANA))
            rig.saveBudget(ownerOf(ANA), withPendingWrite = false)
            savePlan(rig)

            assertNull(rig.session.restoreStoredSession())

            assertNotNull(rig.session.signInQuestion)
            assertFalse(rig.session.isAuthenticated)
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertEquals(listOf(goal), plansIn(rig))
            rig.session.declineSignIn()
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertTrue(rig.session.mayShowBudget("budget-1"))
            assertNull(rig.session.restoreStoredSession())
            assertTrue(rig.session.continueSignIn())
            assertEquals(newOwnerOf(ANA), rig.activeOwner())
        }

    @Test
    fun theSampleBudgetStaysUntilTheSignInGoesAhead() =
        runBlocking {
            val rig = anasRig()
            savePlan(rig)
            val sample = SampleBudget.ENVELOPE.budgetId
            rig.repository.applyFullSnapshot(sample, "generation-1", "cursor-1", expectedCheckpoint = null, records = emptyList())

            assertFalse(signInAtNewAddress(rig))
            assertEquals(setOf("budget-1", sample), rig.repository.findCachedBudgetIds().toSet())

            assertTrue(rig.session.continueSignIn())
            assertEquals(emptyList(), rig.repository.findCachedBudgetIds())
        }

    @Test
    fun openingASavedServerWhileSignedOutAsksBeforeErasingPlans() =
        runBlocking {
            val database = newDatabase()
            val rig = SavedServerRig(database)
            val repository = LocalBudgetRepository(database) { 1_000L }
            seedCachedBudget(repository, rig.preferences(), withPendingWrite = false, saveOwner = false)
            PlanningStore(database.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                .put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val second = rig.session.savedServers.single()
            rig.session.forgetDeviceLocally()

            assertFalse(rig.session.switchToSavedServer(second))

            val question = assertNotNull(rig.session.switchQuestion)
            assertEquals(listOf(goal), question.atRisk.plans)
            assertNull(rig.session.serverSwitchError)
            assertEquals(listOf(SECOND_SERVER), rig.session.savedServers.map { it.serverUrl })
            assertEquals(firstOwner, rig.preferences().read()[AppPreferencesStore.ACTIVE_SERVER_KEY])
            rig.session.clearServerSwitchError()
            assertNull(rig.session.switchQuestion)
            assertEquals(listOf("budget-1"), repository.findCachedBudgetIds())

            assertTrue(rig.session.switchToSavedServer(second, question.atRisk.budgetIds))

            assertEquals(SECOND_SERVER, rig.session.apiClient.currentServerUrl)
            assertEquals(emptyList(), database.planningRecordDao().deviceOnlyPlanningRecords())
        }

    private fun SignInQuestion.plans() = atRisk.plans

    private suspend fun markPlansSent(rig: PeopleRig) {
        val dao = rig.database.planningRecordDao()
        dao.pendingMessages("budget-1").forEach { dao.markSent("budget-1", it.cell, it.timestamp) }
    }
}
