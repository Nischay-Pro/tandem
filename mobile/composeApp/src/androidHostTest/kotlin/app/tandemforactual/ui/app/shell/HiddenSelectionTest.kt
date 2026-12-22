package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.session.SwitchedServer
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningInputs
import kotlin.test.Test
import kotlin.test.assertEquals

class HiddenSelectionTest {
    private val typed = mapOf("shared" to PlanningInputs(extraMoney = "150"), "other" to PlanningInputs(goalMonthly = "200"))
    private val state =
        AppState().apply {
            selectedBudgetId = "shared"
            planningInputsByBudget = typed
        }

    @Test
    fun theNextPersonNeverSeesWhatTheLastOneTyped() {
        clearHiddenSelection(state)

        assertEquals("", state.selectedBudgetId)
        assertEquals(emptyMap(), state.planningInputsByBudget)
    }

    @Test
    fun switchingServersKeepsThem() {
        useSwitchedServer(state, SwitchedServer("https://actual.example.com", ""))

        assertEquals("", state.selectedBudgetId)
        assertEquals(typed, state.planningInputsByBudget)
    }
}
