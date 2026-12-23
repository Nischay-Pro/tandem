package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.mutableStateOf
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.templates.keypadActions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HoldSheetStateTest {
    private fun holdSheet(amountMinor: Long = 0L) =
        HoldSheetState(mutableStateOf(true), mutableStateOf(true), mutableStateOf(amountMinor), AmountEntryState(keypadVisible = true))

    private fun yenBudget() =
        AppState().apply { budgetDisplaySettings = BudgetDisplaySettings("JPY", "¥", 0, "comma-dot", false, "before", false) }

    @Test
    fun yenAreTypedAndWorkedOutInWholeUnits() {
        val state = yenBudget()
        val hold = holdSheet()
        val keys = hold.entry.keypadActions(hold.target(state)) {}

        listOf(1, 5, 0, 0).forEach(keys.onDigit)
        assertEquals(150_000L, hold.amountMinor)
        keys.onDelete()
        assertEquals(15_000L, hold.amountMinor)

        keys.onOperator("×")
        keys.onDigit(2)
        keys.onOperator("÷")
        assertEquals(30_000L, hold.amountMinor)
        keys.onDigit(7)
        keys.onEquals()
        assertEquals(4_300L, hold.amountMinor)
    }

    @Test
    fun yenPastTheLargestAmountStopAtIt() {
        val hold = holdSheet(MAX_TRANSACTION_AMOUNT_MINOR_UNITS)

        val keys = hold.entry.keypadActions(hold.target(yenBudget())) {}
        keys.onDigit(1)

        assertEquals(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, hold.amountMinor)
        assertNotNull(hold.entry.amountEntryMessage)
    }

    @Test
    fun clearingStartsTheHoldAgainFromZero() {
        val hold = holdSheet()
        val keys = hold.entry.keypadActions(hold.target(AppState())) {}
        keys.onDigit(5)
        keys.onOperator("+")

        keys.onClear?.invoke()

        assertEquals(0L, hold.amountMinor)
        assertTrue(hold.entry.sumWaiting.not())
        assertNull(hold.entry.amountEntryMessage)
    }

    @Test
    fun openingSuggestsTheAmountAndShowsTheKeypad() {
        val hold = holdSheet()
        hold.entry.keypadVisible = false

        hold.open(12_000L)

        assertTrue(hold.showDialog && hold.mounted && hold.entry.keypadVisible)
    }
}
