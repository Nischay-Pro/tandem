package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.mutableStateOf
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HoldSheetStateTest {
    private fun holdSheet(amountMinor: Long = 0L) =
        HoldSheetState(
            mutableStateOf(true),
            mutableStateOf(true),
            mutableStateOf(amountMinor),
            mutableStateOf(true),
            mutableStateOf(null),
            mutableStateOf(null),
            mutableStateOf(false),
            mutableStateOf(null),
        )

    private fun yenBudget() =
        AppState().apply { budgetDisplaySettings = BudgetDisplaySettings("JPY", "¥", 0, "comma-dot", false, "before", false) }

    @Test
    fun yenAreTypedAndWorkedOutInWholeUnits() {
        val state = yenBudget()
        val hold = holdSheet()

        listOf(1, 5, 0, 0).forEach { hold.enterDigit(state, it) }
        assertEquals(150_000L, hold.amountMinor)
        hold.deleteDigit(state)
        assertEquals(15_000L, hold.amountMinor)

        hold.chooseOperator(state, "×")
        hold.enterDigit(state, 2)
        hold.chooseOperator(state, "÷")
        assertEquals(30_000L, hold.amountMinor)
        hold.enterDigit(state, 7)
        hold.calculate(state)
        assertEquals(4_300L, hold.amountMinor)
    }

    @Test
    fun yenPastTheLargestAmountStopAtIt() {
        val hold = holdSheet(MAX_TRANSACTION_AMOUNT_MINOR_UNITS)

        hold.enterDigit(yenBudget(), 1)

        assertEquals(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, hold.amountMinor)
        assertNotNull(hold.message)
    }

    @Test
    fun clearingStartsTheHoldAgainFromZero() {
        val hold = holdSheet()
        val state = AppState()
        hold.enterDigit(state, 5)
        hold.chooseOperator(state, "+")

        hold.clear()

        assertEquals(0L, hold.amountMinor)
        assertNull(hold.accumulator)
        assertNull(hold.operator)
        assertFalse(hold.enterNewOperand)
    }
}
