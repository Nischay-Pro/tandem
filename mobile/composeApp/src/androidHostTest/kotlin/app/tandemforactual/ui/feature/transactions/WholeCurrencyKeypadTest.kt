package app.tandemforactual.ui.feature.transactions

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.feature.transactions.components.TransactionAmountEntryState
import app.tandemforactual.ui.feature.transactions.components.keypadActions
import app.tandemforactual.ui.feature.transactions.components.showKeypad
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_largest_amount
import kotlin.test.Test
import kotlin.test.assertEquals

class WholeCurrencyKeypadTest {
    private fun yen(amountMinor: Long = 0L) =
        AppState().apply {
            budgetDisplaySettings = BudgetDisplaySettings("JPY", "¥", 0, "comma-dot", false, "before", false)
            selectedTransactionAmountMinor = -amountMinor
            transactionAmount = formatAmount(amountMinor)
        }

    private fun AppState.stored(): Long? = parseAmountMinorUnits(transactionAmount)

    @Test
    fun typedDigitsAreWholeYen() {
        val state = yen()
        val keypad = TransactionAmountEntryState(keypadVisible = true).keypadActions(state, editing = false) {}

        listOf(1, 5, 0, 0).forEach(keypad.onDigit)
        keypad.onDecimal?.invoke()
        assertEquals("1,500", state.transactionAmount)
        assertEquals(150_000L, state.stored())

        keypad.onDelete()
        assertEquals(15_000L, state.stored())

        keypad.onOperator("×")
        keypad.onDigit(2)
        keypad.onEquals()
        assertEquals("300", state.transactionAmount)

        keypad.onOperator("÷")
        keypad.onDigit(7)
        keypad.onEquals()
        assertEquals("43", state.transactionAmount)
        assertEquals(4_300L, state.stored())
    }

    @Test
    fun openingAndClosingTheKeypadKeepsAStoredFraction() {
        val state = yen(150_050)
        val entry = TransactionAmountEntryState(keypadVisible = false)

        entry.showKeypad(150_050)
        entry.keypadActions(state, editing = true) {}.onDone()

        assertEquals("1,500.50", state.transactionAmount)
        assertEquals(150_050L, state.stored())
    }

    @Test
    fun amountsPastTheLargestAreRefusedWithTheReason() {
        val state = yen()
        val entry = TransactionAmountEntryState(keypadVisible = true)
        val keypad = entry.keypadActions(state, editing = false) {}
        val message = uiText(Res.string.transactions_largest_amount, "¥10,000,000")

        listOf(1, 0, 0, 0, 0, 0, 0, 1).forEach(keypad.onDigit)
        assertEquals("1,000,000", state.transactionAmount)
        assertEquals(message, entry.amountEntryMessage)

        keypad.onOperator("×")
        listOf(1, 1).forEach(keypad.onDigit)
        keypad.onEquals()
        assertEquals(message, entry.amountEntryMessage)
    }
}
