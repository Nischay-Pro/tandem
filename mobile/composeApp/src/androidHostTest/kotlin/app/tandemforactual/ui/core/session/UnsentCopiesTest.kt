package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.hasUnresolvedWrites
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_remove_budget_blocked
import app.tandemforactual.ui.generated.resources.session_remove_server_blocked
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_pending
import app.tandemforactual.ui.generated.resources.session_sign_in_pending_other_account
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_other_person
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_pending
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val OTHER_ADDRESS = "https://new.example.test"

/** Deleting a copy whose changes were applied here but never reached Actual, with nothing left waiting in the outbox. */
@RunWith(RobolectricTestRunner::class)
class UnsentCopiesTest {
    /** A test that hangs fails here, with where it's stuck, instead of holding up the whole run. */
    @get:Rule
    val limit: Timeout = Timeout.seconds(60)

    private suspend fun anasRig(
        copy: ActualBudgetFiles,
        vault: EncryptedBudgetVault? = null,
    ): PeopleRig {
        val rig = PeopleRig(budgetFiles = copy, vault = vault)
        assertTrue(rig.signIn(ANA))
        rig.saveBudget(ownerOf(ANA), withPendingWrite = false)
        return rig
    }

    private suspend fun signInElsewhere(rig: PeopleRig) = rig.session.signInWithApiKey(OTHER_ADDRESS, "token-$ANA")

    @Test
    fun removingABudgetWaitsUntilItsCopyWasSent() =
        runBlocking {
            val copy = ChangedCopy()
            val session = anasRig(copy).session
            val refusal = uiText(Res.string.session_remove_budget_blocked)

            assertEquals(refusal, session.removeBudgetBlocker("budget-1"))
            assertEquals(refusal, session.removeBudgetFromDevice("budget-1", null))
            assertEquals(emptyList(), copy.removed)

            copy.changes = 0
            assertFalse(session.mayLoseChanges("budget-1"))
            assertNull(session.removeBudgetFromDevice("budget-1", null))
            assertEquals(listOf("budget-1"), copy.removed)
        }

    @Test
    fun aCopyThatCantTellIsWarnedAboutButNeverKeepsSomeoneStuck() =
        runBlocking {
            for (copy in listOf(ChangedCopy(exact = false), ChangedCopy(readable = false))) {
                val session = anasRig(copy).session

                assertNull(session.removeBudgetBlocker("budget-1"))
                assertNull(session.signOutBlocker())
                assertTrue(session.mayLoseChanges("budget-1"))
                assertTrue(session.planLossForAll("budget-1").changes)
            }
        }

    @Test
    fun changesActualCanNoLongerTakeAreWarnedAboutInsteadOfRefused() =
        runBlocking {
            val session = anasRig(ChangedCopy()).session
            session.replacedBudgets.report("budget-1", FILE_HAS_RESET_ERROR_CODE)

            assertNull(session.removeBudgetBlocker("budget-1"))
            assertNull(session.signOutBlocker())
            assertTrue(session.planLossFor("budget-1").changes)
        }

    @Test
    fun aLockedCopyGetsOnlyTheLockedWarning() =
        runBlocking {
            val session = anasRig(SealedCopy, LockedVault).session

            val loss = session.planLossFor("budget-1")

            assertTrue(loss.locked)
            assertFalse(loss.changes)
            assertNull(session.signOutBlocker())
        }

    @Test
    fun signingOutAndErasingWaitsUntilEveryCopyWasSent() =
        runBlocking {
            val copy = ChangedCopy()
            val rig = anasRig(copy)

            assertFalse(rig.session.signOutAndClearLocalData())
            assertEquals(listOf<Any>("Home"), (rig.session.signOutError as UiText.Resource).args)
            assertEquals(Res.string.session_sign_out_blocked_pending, rig.session.signOutError.resource())
            assertEquals(listOf("budget-1"), rig.repository.findCachedBudgetIds())

            copy.changes = 0
            assertFalse(rig.session.planLossForAll("budget-1").changes)
            assertTrue(rig.session.signOutAndClearLocalData())
            assertEquals(listOf("budget-1"), copy.removed)
        }

    @Test
    fun erasingWaitsForSomeoneElsesCopyToo() =
        runBlocking {
            val rig = anasRig(ChangedCopy())
            rig.session.forgetDeviceLocally()
            assertTrue(rig.signIn(BEN))

            assertEquals(uiText(Res.string.session_sign_out_blocked_other_person), rig.session.signOutBlocker())
        }

    @Test
    fun signingInAtAnotherAddressIsRefusedWhileACopyHoldsChanges() =
        runBlocking {
            val copy = ChangedCopy()
            val rig = anasRig(copy)

            assertFalse(signInElsewhere(rig))

            assertNull(rig.session.signInQuestion)
            assertEquals(uiText(Res.string.session_sign_in_pending_other_account), rig.session.signInError)
            assertEquals(emptyList(), copy.removed)

            copy.changes = 0
            assertTrue(signInElsewhere(rig))
            assertEquals(listOf("budget-1"), copy.removed)
        }

    @Test
    fun signingInAtAnotherAddressAsksWhenACopyCantTell() =
        runBlocking {
            for (copy in listOf(ChangedCopy(exact = false), ChangedCopy(readable = false))) {
                val rig = anasRig(copy)

                assertFalse(signInElsewhere(rig))

                val atRisk = assertNotNull(rig.session.signInQuestion).atRisk
                assertEquals(setOf("budget-1"), atRisk.changedBudgetIds)
                assertFalse(atRisk.canBeKept)
                assertEquals(emptyList(), copy.removed)

                assertTrue(rig.session.continueSignIn())
                assertEquals(listOf("budget-1"), copy.removed)
            }
        }

    @Test
    fun switchingServersWaitsUntilTheCurrentCopiesWereSent() =
        runBlocking {
            val copy = ChangedCopy()
            val rig = savedServerRig(copy)

            assertFalse(rig.session.switchToSavedServer(rig.session.savedServers.single()))
            assertEquals(Res.string.session_server_switch_blocked_pending, rig.session.serverSwitchError.resource())

            copy.changes = 0
            assertTrue(rig.session.switchToSavedServer(rig.session.savedServers.single()))
            assertEquals(emptyList(), copy.removed, "both servers stay saved")
        }

    @Test
    fun openingASavedServerWhileSignedOutRefusesOrAsksBeforeErasingACopy() =
        runBlocking {
            for (exact in listOf(true, false)) {
                val copy = ChangedCopy(exact = exact)
                val rig = savedServerRig(copy)
                val second = rig.session.savedServers.single()
                rig.session.forgetDeviceLocally()

                assertFalse(rig.session.switchToSavedServer(second))

                assertEquals(emptyList(), copy.removed)
                if (exact) {
                    assertNull(rig.session.switchQuestion)
                    assertEquals(Res.string.session_server_switch_blocked_pending, rig.session.serverSwitchError.resource())
                } else {
                    val atRisk = assertNotNull(rig.session.switchQuestion).atRisk
                    assertEquals(setOf("budget-1"), atRisk.changedBudgetIds)
                }
            }
        }

    @Test
    fun removingASavedServerWaitsUntilItsCopiesWereSent() =
        runBlocking {
            val copy = ChangedCopy()
            val rig = savedServerRig(copy)
            val second = rig.session.savedServers.single()
            rig.preferences().claimBudgets(second.owner, listOf("budget-1"))

            assertFalse(rig.session.removeSavedServer(second, vault = null))
            assertEquals(uiText(Res.string.session_remove_server_blocked), rig.session.serverSwitchError)
            assertEquals(emptyList(), copy.removed)

            copy.changes = 0
            assertFalse(rig.session.planLossFor(second).changes)
            assertTrue(rig.session.removeSavedServer(second, vault = null))
            assertEquals(listOf("budget-1"), copy.removed)
        }

    /** Signed in to the first server with `budget-1` saved here, and the second server added. */
    private suspend fun savedServerRig(copy: ChangedCopy): SavedServerRig {
        val database = newDatabase()
        val rig = SavedServerRig(database, budgetFiles = copy)
        seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, rig.preferences(), withPendingWrite = false, saveOwner = false)
        assertTrue(rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap()))
        return rig
    }

    @Test
    fun changesTheOldServerCanNoLongerTakeAreAskedAboutInsteadOfRefused() =
        runBlocking {
            for (budgetGone in listOf(true, false)) {
                val copy = ChangedCopy()
                val rig = anasRig(copy)
                if (budgetGone) rig.server.access = emptyMap() else rig.server.goneHosts += "people.example.test"

                assertFalse(signInElsewhere(rig))

                val atRisk = assertNotNull(rig.session.signInQuestion).atRisk
                assertEquals(setOf("budget-1"), atRisk.lostBudgetIds)
                assertEquals(setOf(PEOPLE_SERVER), atRisk.lostServerUrls)
                assertEquals(emptySet(), atRisk.changedBudgetIds)
                assertEquals(emptyList(), copy.removed)

                rig.session.declineSignIn()
                assertEquals(PEOPLE_SERVER, rig.session.apiClient.currentServerUrl)
                assertFalse(signInElsewhere(rig))
                assertTrue(rig.session.continueSignIn())
                assertEquals(listOf("budget-1"), copy.removed)
            }
        }

    @Test
    fun waitingEditsForAServerThatIsGoneAreAskedAboutAndGoWithTheirBudget() =
        runBlocking {
            val rig = PeopleRig()
            assertTrue(rig.signIn(ANA))
            rig.saveBudget(ownerOf(ANA), withPendingWrite = true)
            rig.server.goneHosts += "people.example.test"

            assertFalse(signInElsewhere(rig))
            val atRisk = assertNotNull(rig.session.signInQuestion).atRisk
            assertEquals(setOf("budget-1"), atRisk.lostBudgetIds)
            assertTrue(rig.repository.hasUnresolvedWrites())

            assertTrue(rig.session.continueSignIn())
            assertFalse(rig.repository.hasUnresolvedWrites())
        }

    @Test
    fun someoneElsesListNeverMakesAnotherPersonsChangesCountAsLost() =
        runBlocking {
            val copy = ChangedCopy()
            val rig = anasRig(copy)
            rig.session.forgetDeviceLocally()
            assertTrue(rig.signIn(BEN))

            assertFalse(rig.session.signInWithApiKey(OTHER_ADDRESS, "token-$BEN"))

            assertNull(rig.session.signInQuestion)
            assertEquals(uiText(Res.string.session_sign_in_pending_other_account), rig.session.signInError)
            assertEquals(emptyList(), copy.removed)
        }

    @Test
    fun anAddressThatAnswersWithAPageStillCountsAsThere() =
        runBlocking {
            val rig = anasRig(ChangedCopy())
            rig.server.pageHosts += "people.example.test"

            assertFalse(signInElsewhere(rig))

            assertNull(rig.session.signInQuestion)
            assertEquals(uiText(Res.string.session_sign_in_pending_other_account), rig.session.signInError)
        }

    @Test
    fun anotherServerNeverGetsThePreviousSignInsHeaders() =
        runBlocking {
            val rig = anasRig(ChangedCopy())
            rig.session.apiClient.customHeaders = mapOf("X-Gate" to "secret")
            rig.preferences.updateAll { mapOf(AppPreferencesStore.BUDGET_SERVERS_KEY to budgetServersOf(THIRD_SERVER)) }
            rig.server.gateHeaders.clear()

            signInElsewhere(rig)

            assertFalse("third.example.test" to "secret" in rig.server.gateHeaders)
        }

    private fun budgetServersOf(serverUrl: String): String {
        val owner = serverIdentity(serverUrl, "actual:third.example.test")
        return JsonObject(mapOf("budget-1" to JsonPrimitive(owner))).toString()
    }

    @Test
    fun someoneElseLearnsOnlyThatChangesWouldBeLost() =
        runBlocking {
            val rig = anasRig(ChangedCopy())
            rig.server.goneHosts += "people.example.test"

            assertFalse(rig.session.signInWithApiKey(OTHER_ADDRESS, "token-$BEN"))

            val atRisk = assertNotNull(rig.session.signInQuestion).atRisk
            assertTrue(atRisk.losesHiddenChanges)
            assertEquals(emptySet(), atRisk.lostBudgetIds + atRisk.lostServerUrls)
        }

    @Test
    fun openingASavedServerAfterTheOldOneWentAsksAboutItsChanges() =
        runBlocking {
            val copy = ChangedCopy()
            val rig = savedServerRig(copy)
            val second = rig.session.savedServers.single()
            rig.session.forgetDeviceLocally()
            rig.gone = true

            assertFalse(rig.session.switchToSavedServer(second))

            assertNull(rig.session.serverSwitchError)
            val atRisk = assertNotNull(rig.session.switchQuestion).atRisk
            assertEquals(setOf("budget-1"), atRisk.lostBudgetIds)
            assertEquals(emptyList(), copy.removed)

            assertTrue(rig.session.switchToSavedServer(second, atRisk.budgetIds))
            assertEquals(listOf("budget-1"), copy.removed)
        }

    @Test
    fun aCopySetAsideWithChangesIsMentionedWhereverItGoesToo() =
        runBlocking {
            val rig = anasRig(ChangedCopy(changes = 0, setAside = true))

            assertTrue(rig.session.planLossFor("budget-1").earlierCopies)
            assertTrue(rig.session.planLossForAll("budget-1").earlierCopies)
            assertFalse(rig.session.planLossFor("budget-1").changes)
            assertFalse(rig.session.planLossFor("budget-2").earlierCopies)
            assertFalse(signInElsewhere(rig))
            val atRisk = assertNotNull(rig.session.signInQuestion).atRisk
            assertEquals(setOf("budget-1"), atRisk.earlierCopyBudgetIds)
        }
}
