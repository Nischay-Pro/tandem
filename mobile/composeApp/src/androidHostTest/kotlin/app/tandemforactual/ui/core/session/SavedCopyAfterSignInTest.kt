package app.tandemforactual.ui.core.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which budgets signing in again may go straight back to. */
@RunWith(RobolectricTestRunner::class)
class SavedCopyAfterSignInTest {
    @Test
    fun aCopySavedForThePersonIsReadyToOpen() =
        withRig { rig ->
            assertTrue(rig.signIn(ANA))
            rig.saveBudget(ownerOf(ANA), withPendingWrite = false)

            assertTrue(rig.signIn(ANA))

            assertTrue(rig.session.hasBudget("budget-1"))
        }

    @Test
    fun aBudgetOnlyOnTheServerStillNeedsItsFirstDownload() =
        withRig { rig ->
            assertTrue(rig.signIn(ANA))

            assertEquals(listOf("budget-1"), rig.session.budgets.map { it.budgetId })
            assertFalse(rig.session.hasBudget("budget-1"))
        }

    @Test
    fun aCopyKeptForSomeoneElseIsNot() =
        withRig { rig ->
            rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
            assertTrue(rig.signIn(ANA))
            rig.saveBudget(ownerOf(ANA), withPendingWrite = false)

            assertTrue(rig.signIn(BEN))

            assertFalse(rig.session.hasBudget("budget-1"))
        }

    @Test
    fun aCopyErasedByAChangedAddressIsNot() =
        withRig { rig ->
            assertTrue(rig.signIn(ANA))
            rig.saveBudget(ownerOf(ANA), withPendingWrite = false)

            assertTrue(rig.session.signInWithApiKey("https://moved.example.test", "token-$ANA"))

            assertEquals(listOf("budget-1"), rig.session.budgets.map { it.budgetId })
            assertFalse(rig.session.hasBudget("budget-1"))
        }

    private fun withRig(check: suspend (PeopleRig) -> Unit) =
        runBlocking {
            val rig = PeopleRig()
            try {
                check(rig)
                rig.session.stopWork()
            } finally {
                rig.database.close()
            }
        }
}
