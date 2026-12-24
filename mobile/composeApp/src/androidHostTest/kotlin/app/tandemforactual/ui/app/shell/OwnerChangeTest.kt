package app.tandemforactual.ui.app.shell

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.session.ANA
import app.tandemforactual.ui.core.session.BEN
import app.tandemforactual.ui.core.session.PeopleRig
import app.tandemforactual.ui.core.session.SwitchedServer
import app.tandemforactual.ui.core.session.loadBudgets
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningInputs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OwnerChangeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val typed = mapOf("budget-1" to PlanningInputs(extraMoney = "150"), "budget-2" to PlanningInputs(goalMonthly = "200"))
    private val state =
        AppState().apply {
            planningInputsByBudget = typed
            automationBudgets = "named"
        }
    private var ownerChanges = 0

    /** Ana's sign-in has run out, with inputs typed and no budget open. */
    private fun expiredRig(): PeopleRig {
        val rig = PeopleRig()
        runBlocking { assertTrue(rig.signIn(ANA)) }
        composeTestRule.setContent { OwnerChangeEffect(state, rig.session) { ownerChanges += 1 } }
        composeTestRule.waitForIdle()
        rig.server.signInsWork = false
        runBlocking { rig.session.loadBudgets() }
        assertNotNull(rig.session.budgetError)
        rig.server.signInsWork = true
        assertEquals("", state.selectedBudgetId)
        assertEquals(typed, state.planningInputsByBudget)
        return rig
    }

    @Test
    fun someoneElseSigningInAfterAnExpiryNeverSeesWhatTheLastPersonTyped() {
        val rig = expiredRig()

        runBlocking { assertTrue(rig.signIn(BEN)) }

        assertEquals(emptyMap(), state.planningInputsByBudget)
        assertEquals("", state.automationBudgets)
        assertEquals(1, ownerChanges)
    }

    @Test
    fun theSamePersonSigningBackInKeepsWhatTheyTyped() {
        val rig = expiredRig()

        runBlocking { assertTrue(rig.signIn(ANA, token = "token-ana-again")) }

        assertEquals(typed, state.planningInputsByBudget)
        assertEquals("named", state.automationBudgets)
        assertEquals(0, ownerChanges)
    }

    @Test
    fun switchingServersKeepsWhatWasTypedForBudgetsThatStay() {
        state.selectedBudgetId = "budget-1"

        useSwitchedServer(state, SwitchedServer("https://actual.example.com", ""))

        assertEquals("", state.selectedBudgetId)
        assertEquals(typed, state.planningInputsByBudget)
    }
}
