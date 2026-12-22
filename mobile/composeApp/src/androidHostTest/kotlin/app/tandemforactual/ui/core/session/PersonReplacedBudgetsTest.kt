package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.hasUnresolvedWrites
import app.tandemforactual.data.store.personPrincipal
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.cachedBudgetsWithLocalSnapshots
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.core.state.encodeCachedBudgetCatalog
import app.tandemforactual.ui.core.state.rememberBudgetNames
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_other_person
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_pending
import app.tandemforactual.ui.generated.resources.session_sync_other_account
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Copies of budgets the server no longer has, on a device more than one person signs in on. */
@RunWith(RobolectricTestRunner::class)
class PersonReplacedBudgetsTest {
    @Test
    fun aReplacedCopyWithItsNameAndEditsShowsOnlyToItsOwner() =
        withReplacedBudgetOf(ANA) { rig ->
            var names = encodeCachedBudgetCatalog(listOf(BudgetCatalogItem("budget-1", "Household", false)))

            suspend fun shownNames(): List<String> {
                names = rememberBudgetNames(names, rig.session.budgets, rig.session.localBudgetIdsOnDevice())
                return cachedBudgetsWithLocalSnapshots(decodeCachedBudgetCatalog(names), rig.session.cachedBudgets).map { it.name }
            }
            assertEquals(listOf("Household"), shownNames())
            assertEquals(setOf("budget-1"), rig.session.budgetsKeepingChanges())

            rig.session.forgetDevice()
            assertEquals(emptyList(), shownNames())
            assertTrue(rig.session.budgetsKeepingChanges().isEmpty())

            rig.signIn(BEN)
            assertEquals(emptyList(), shownNames())
            assertTrue(rig.session.budgetsKeepingChanges().isEmpty())
            assertEquals(listOf("budget-2"), rig.session.budgets.map { it.budgetId })

            rig.session.forgetDevice()
            rig.signIn(ANA)
            assertEquals(listOf("Household"), shownNames())
            assertEquals(setOf("budget-1"), rig.session.budgetsKeepingChanges())
            assertTrue("budget-1" in rig.session.replacedBudgets)
        }

    @Test
    fun aSyncThatReachedTheBudgetNeverShowsItToSomeoneElse() =
        withReplacedBudgetOf(ANA) { rig ->
            rig.session.forgetDevice()
            rig.signIn(BEN)

            rig.session.replacedBudgets.found("budget-1")

            assertEquals(emptyList(), rig.session.loadCachedBudgets())
            assertEquals(listOf("budget-2"), rig.session.budgets.map { it.budgetId })
            assertFalse(rig.session.mayShowBudget("budget-1"))
            assertNull(rig.session.synchronize("budget-1", null))
            assertFalse("/sync/sync" in rig.server.paths)
        }

    @Test
    fun whatOneSignInLearnedAboutABudgetIsForgottenWithIt() =
        runBlocking {
            val rig = PeopleRig()
            rig.signIn(ANA)
            rig.session.replacedBudgets.report("budget-1", FILE_HAS_RESET_ERROR_CODE)
            val ben = storedSession(PEOPLE_SERVER, personPrincipal(anyonePrincipal, BEN))

            rig.session.acceptAuthenticatedIdentity(rig.session.apiClient.restoreStoredSession(ben), null)

            assertFalse("budget-1" in rig.session.replacedBudgets)
        }

    @Test
    fun onlyTheOwnerCanRemoveAnEditFromAReplacedCopy() =
        withReplacedBudgetOf(ANA) { rig ->
            rig.session.forgetDevice()
            rig.signIn(BEN)

            for (openBudget in listOf("budget-1", "budget-2")) {
                rig.session.conflicts.discardWrite(openBudget, "edit-1")

                assertEquals(uiText(Res.string.session_sync_other_account), rig.session.transactionWriteMessage)
                assertEquals(QUEUED_STATUS, rig.repository.findWrite("edit-1")?.status)
            }

            rig.session.forgetDevice()
            rig.signIn(ANA)
            rig.session.conflicts.discardWrite("budget-1", "edit-1")

            assertFalse(rig.repository.hasUnresolvedWrites())
            assertTrue(rig.session.budgetsKeepingChanges().isEmpty())
        }

    @Test
    fun aReplacedCopysEditsHoldUpErasingUntilTheirOwnerRemovesThem() =
        withReplacedBudgetOf(ANA) { rig ->
            assertEquals(Res.string.session_sign_out_blocked_pending, rig.session.signOutBlocker().resource())
            rig.session.forgetDevice()
            rig.signIn(BEN)
            assertEquals(emptySet(), rig.session.abandonedBudgetIds)
            assertEquals(uiText(Res.string.session_sign_out_blocked_other_person), rig.session.signOutBlocker())

            rig.session.forgetDevice()
            rig.signIn(ANA)
            rig.session.conflicts.discardWrite("budget-1", "edit-1")

            assertNull(rig.session.signOutBlocker())
        }

    /** [owner] signed in with an edit waiting in `budget-1`, which the server has replaced with a shared `budget-2`. */
    private fun withReplacedBudgetOf(
        owner: String,
        block: suspend (PeopleRig) -> Unit,
    ) = runBlocking {
        val rig = PeopleRig()
        rig.server.access = mapOf("budget-2" to setOf(ANA, BEN))
        rig.saveBudget(ownerOf(owner), withPendingWrite = true)
        rig.signIn(owner)
        block(rig)
        rig.session.stopWork()
    }
}
