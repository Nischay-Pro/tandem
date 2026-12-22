package app.tandemforactual.ui.feature.about

import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningInputs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class ForgetBudgetHereTest {
    @Test
    fun onlyTheRemovedBudgetLosesItsPlanningInputs() {
        val kept = PlanningInputs(goalMonthly = "200")
        val state =
            AppState().apply {
                selectedBudgetId = "removed"
                planningInputsByBudget = mapOf("removed" to PlanningInputs(extraMoney = "150"), "kept" to kept)
            }

        runBlocking { forgetBudgetHere(state, "removed", authenticator = null, keyStore = null) }

        assertEquals(mapOf("kept" to kept), state.planningInputsByBudget)
        assertEquals("", state.selectedBudgetId)
    }
}
