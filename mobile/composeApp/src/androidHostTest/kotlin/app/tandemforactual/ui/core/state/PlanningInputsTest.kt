package app.tandemforactual.ui.core.state

import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.data.planning.GoalSplit
import app.tandemforactual.data.planning.PayoffStrategy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class PlanningInputsTest {
    private val typed =
        PlanningInputs(
            goalMonthly = "",
            goalSplit = GoalSplit.EVEN,
            goalOrder = listOf("trip", "boat"),
            debtStrategy = PayoffStrategy.SNOWBALL,
            debtExtraMinor = 2_500L,
            whatIfIncomeChangeMinor = -10_000L,
            whatIfSpendingChangeMinor = 5_000L,
            whatIfToDebtPercent = 75L,
            extraMoney = "150",
        )

    @Test
    fun eachBudgetKeepsItsOwnInputs() {
        val state = AppState().apply { selectedBudgetId = "first" }
        state.updatePlanningInputs { copy(goalMonthly = "200") }
        state.updatePlanningInputs { copy(debtExtraMinor = 2_500L) }
        state.selectedBudgetId = "second"
        assertEquals(PlanningInputs(), state.planningInputs)
        state.selectedBudgetId = "first"
        assertEquals(PlanningInputs(goalMonthly = "200", debtExtraMinor = 2_500L), state.planningInputs)

        state.clearBudgetSession()
        assertEquals(emptyMap(), state.planningInputsByBudget)
    }

    @Test
    fun inputsSurviveTheAppBeingRestored() {
        val byBudget = mapOf("first" to typed, "second" to PlanningInputs())
        assertEquals(byBudget, decodePlanningInputs(encodePlanningInputs(byBudget)))
    }

    @Test
    fun theAppStateSaverKeepsEveryBudgetsInputs() {
        val state = AppState().apply { planningInputsByBudget = mapOf("first" to typed, "second" to PlanningInputs(extraMoney = "20")) }
        val saved = with(AppState.Saver) { SaverScope { true }.save(state) }
        assertEquals(state.planningInputsByBudget, AppState.Saver.restore(assertNotNull(saved))?.planningInputsByBudget)
    }

    @Test
    fun unreadableInputsStartOver() {
        assertEquals(emptyMap(), decodePlanningInputs(null))
        assertEquals(emptyMap(), decodePlanningInputs("not json"))
        assertEquals(emptyMap(), decodePlanningInputs("[]"))
        assertEquals(mapOf("first" to PlanningInputs()), decodePlanningInputs("""{"first":{"goalSplit":"NEWER"}}"""))
    }
}
