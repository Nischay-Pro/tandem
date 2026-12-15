package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.toBudgetCap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class MoneyMoveTest {
    private val assigned = mapOf("food" to 300_00L, "rent" to 900_00L)

    private val format: (Long) -> String = { "$" + it / 100 }

    private val usd =
        BudgetDisplaySettings(
            currencyCode = "USD",
            currencySymbol = "$",
            currencyFractionDigits = 2,
            numberFormat = "comma-dot",
            hideFraction = false,
            currencySymbolPosition = "before",
            currencySpaceBetweenAmountAndSymbol = false,
        )

    private fun move(
        fromId: String,
        toId: String,
        amountMinor: Long?,
        toBudgetMinor: Long? = 200_00,
    ) = moneyMove(fromId, toId, amountMinor, assigned::get, toBudgetMinor, format)

    @Test
    fun movingBetweenCategoriesUndoesByRestoringBothAssignedAmounts() {
        val between = MoneyMove.Between("food", "rent", 50_00, 300_00, 900_00, "$50")
        assertEquals(between, move("food", "rent", 50_00))
        assertEquals(MoneyMove.Undo(between), between.undo())
        assertEquals(between, between.undo().undo())
    }

    @Test
    fun toBudgetOnEitherSideIsAMoveSoItsNoteLineIsWrittenAndUndone() {
        assertEquals(MoneyMove.Between(TO_BUDGET_ID, "food", 25_00, 0, 300_00, "$25"), move(TO_BUDGET_ID, "food", 25_00))
        assertEquals(MoneyMove.Between("rent", TO_BUDGET_ID, 100_00, 900_00, 0, "$100"), move("rent", TO_BUDGET_ID, 100_00))
    }

    @Test
    fun aMoveOutOfToBudgetMovesNoMoreThanItHasLikeActual() {
        assertEquals(MoneyMove.Between(TO_BUDGET_ID, "food", 200_00, 0, 300_00, "$200"), move(TO_BUDGET_ID, "food", 250_00))
        assertNull(move(TO_BUDGET_ID, "food", 1_00, toBudgetMinor = 0))
        assertNull(move(TO_BUDGET_ID, "food", 1_00, toBudgetMinor = -5_00))
        assertNull(move(TO_BUDGET_ID, "food", 1_00, toBudgetMinor = null))
        val intoToBudget = MoneyMove.Between("food", TO_BUDGET_ID, 250_00, 300_00, 0, "$250")
        assertEquals(intoToBudget, move("food", TO_BUDGET_ID, 250_00, toBudgetMinor = 0))
        assertEquals(40_00L, toBudgetCap(90_00, 40_00))
        assertEquals(0L, toBudgetCap(90_00, -10_00))
    }

    @Test
    fun theNoteKeepsEveryDecimalEvenWhenTheAppHidesThem() {
        val hidden = usd.copy(hideFraction = true)
        assertEquals(formatCurrency(136_50, usd), noteAmountFormat(hidden)(136_50))
        assertNotEquals(formatCurrency(136_50, hidden), noteAmountFormat(hidden)(136_50))
    }

    @Test
    fun anAssignedAmountUndoesToThePreviousAmount() {
        assertEquals(MoneyMove.SetAssigned("food", 300_00, 325_00), MoneyMove.SetAssigned("food", 325_00, 300_00).undo())
    }

    @Test
    fun nothingMovesUntilBothSidesAndAnAmountAreChosen() {
        assertNull(move("food", "food", 1_00))
        assertNull(move("", "food", 1_00))
        assertNull(move("food", "", 1_00))
        assertNull(move("food", "rent", 0))
        assertNull(move("food", "rent", null))
        assertNull(move(TO_BUDGET_ID, "gone", 1_00))
        assertNull(move("gone", "food", 1_00))
        assertNull(move("food", "gone", 1_00))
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
        val capped = MoneyMove.Between(TO_BUDGET_ID, "rent", 75_00, 0, 900_00, formatCurrency(75_00, usd))
        assertEquals(capped, choices.move(TO_BUDGET_ID, "rent", 100_00, usd))
        assertNull(choices.assigned(TO_BUDGET_ID))

        val (values, groups) = choices.excluding("food")
        assertEquals(listOf(TO_BUDGET_ID, "rent"), values.map { it.id })
        assertEquals(listOf("Bills"), groups.map { it.title })
        assertEquals(true, groups.single().searchByTitle)
    }
}
