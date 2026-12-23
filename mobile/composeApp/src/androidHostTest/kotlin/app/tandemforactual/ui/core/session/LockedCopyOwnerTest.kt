package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.ui.core.CACHED_BUDGET_CATALOG_KEY
import app.tandemforactual.ui.core.state.encodeCachedBudgetCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Whose locked encrypted copies a list may show, and whose copy of a budget the server no longer lists. */
@RunWith(RobolectricTestRunner::class)
class LockedCopyOwnerTest {
    private val savings = BudgetCatalogItem("savings", "Savings", true)

    private object SavingsVault : EncryptedBudgetVault by LockedVault {
        override fun hasStore(budgetId: String) = budgetId == "savings"
    }

    @Test
    fun aLockedCopyShowsForItsOwnerOnly() =
        withRig { rig ->
            assertTrue(rig.signIn(ANA))
            rig.preferences.claimBudgets(ownerOf(ANA), listOf("savings"))
            assertEquals(listOf(savings), rig.shown())

            rig.session.hideBudgetsOf(ownerOf(ANA))
            assertEquals(emptyList(), rig.shown())
        }

    @Test
    fun aLockedCopyIsNotShownToAnotherPerson() =
        withRig { rig ->
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            assertTrue(rig.signIn(ANA))
            rig.preferences.claimBudgets(ownerOf(ANA), listOf("savings"))

            assertTrue(rig.signIn(BEN))

            assertEquals(emptyList(), rig.shown())
        }

    @Test
    fun aLockedCopyNoOneClaimedBelongsToWhoeverSignsOut() =
        withRig { rig ->
            assertTrue(rig.signIn(ANA))
            rig.rememberSavings()
            assertEquals(listOf(savings), rig.shown())

            rig.session.hideBudgetsOf(ownerOf(ANA))

            assertEquals(ownerOf(ANA), rig.session.budgetServerMap()["savings"])
            assertEquals(emptyList(), rig.shown())
        }

    @Test
    fun aLockedCopyNoOneClaimedBelongsToWhoWasSignedInBeforeAnotherPerson() =
        withRig { rig ->
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            assertTrue(rig.signIn(ANA))
            rig.rememberSavings()

            assertTrue(rig.signIn(BEN))

            assertEquals(ownerOf(ANA), rig.session.budgetServerMap()["savings"])
            assertEquals(emptyList(), rig.shown())
        }

    private suspend fun PeopleRig.shown() = session.encryptedBudgetsHere(listOf(savings), SavingsVault)

    private suspend fun PeopleRig.rememberSavings() =
        preferences.putValue(CACHED_BUDGET_CATALOG_KEY, encodeCachedBudgetCatalog(listOf(savings)))

    private fun withRig(check: suspend (PeopleRig) -> Unit) =
        runBlocking {
            val rig = PeopleRig(vault = SavingsVault)
            try {
                check(rig)
                rig.session.stopWork()
            } finally {
                rig.database.close()
            }
        }
}
