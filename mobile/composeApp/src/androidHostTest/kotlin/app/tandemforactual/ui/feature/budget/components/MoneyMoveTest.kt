package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoneyMoveTest {
    private val assigned = mapOf("food" to 300_00L, "rent" to 900_00L)

    @Test
    fun movingBetweenCategoriesUndoesByRestoringBothAssignedAmounts() {
        val move = moneyMove("food", "rent", 50_00, assigned::get)
        val between = MoneyMove.Between("food", "rent", 50_00, 300_00, 900_00)
        assertEquals(between, move)
        assertEquals(MoneyMove.Undo(between), move?.undo())
        assertEquals(between, move?.undo()?.undo())
    }

    @Test
    fun toBudgetOnEitherSideChangesOnlyTheCategorysAssignedAmount() {
        val fromToBudget = moneyMove(TO_BUDGET_ID, "food", 25_00, assigned::get)
        assertEquals(MoneyMove.SetAssigned("food", 325_00, 300_00), fromToBudget)
        assertEquals(MoneyMove.SetAssigned("food", 300_00, 325_00), fromToBudget?.undo())
        assertEquals(MoneyMove.SetAssigned("rent", 800_00, 900_00), moneyMove("rent", TO_BUDGET_ID, 100_00, assigned::get))
    }

    @Test
    fun movingCarriedOverMoneyToBudgetLeavesANegativeAssignedAmountLikeActual() {
        assertEquals(MoneyMove.SetAssigned("food", -200_00, 300_00), moneyMove("food", TO_BUDGET_ID, 500_00, assigned::get))
    }

    @Test
    fun nothingMovesUntilBothSidesAndAnAmountAreChosen() {
        assertNull(moneyMove("food", "food", 1_00, assigned::get))
        assertNull(moneyMove("", "food", 1_00, assigned::get))
        assertNull(moneyMove("food", "", 1_00, assigned::get))
        assertNull(moneyMove("food", "rent", 0, assigned::get))
        assertNull(moneyMove("food", "rent", null, assigned::get))
        assertNull(moneyMove(TO_BUDGET_ID, "gone", 1_00, assigned::get))
        assertNull(moneyMove("gone", "food", 1_00, assigned::get))
        assertNull(moneyMove("food", "gone", 1_00, assigned::get))
    }

    @Test
    fun choicesListToBudgetFirstAndLeaveOutTheOtherSide() {
        val choices =
            MoveMoneyChoices(
                listOf(
                    "Bills" to LiveCategorySummary("rent", "Rent", 900_00, 0, 900_00),
                    "Food" to LiveCategorySummary("food", "Food", 300_00, -320_00, -20_00),
                ),
                toBudgetMinor = 75_00,
                toBudgetLabel = "To budget",
            )
        assertEquals(SelectorItem(TO_BUDGET_ID, "To budget", 75_00), choices.item(TO_BUDGET_ID))
        assertEquals(-20_00L, choices.item("food")?.balanceMinor)
        assertEquals(300_00L, choices.assigned("food"))
        assertNull(choices.assigned(TO_BUDGET_ID))

        val (values, groups) = choices.excluding("food")
        assertEquals(listOf(TO_BUDGET_ID, "rent"), values.map { it.id })
        assertEquals(listOf("Bills"), groups.map { it.title })
        assertEquals(true, groups.single().searchByTitle)
    }
}
