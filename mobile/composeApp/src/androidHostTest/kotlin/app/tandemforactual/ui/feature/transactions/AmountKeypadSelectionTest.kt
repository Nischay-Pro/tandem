package app.tandemforactual.ui.feature.transactions

import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.feature.transactions.components.TransactionAmountEntryState
import app.tandemforactual.ui.feature.transactions.components.keypadActions
import app.tandemforactual.ui.feature.transactions.components.pendingExpression
import app.tandemforactual.ui.feature.transactions.components.showKeypad
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AmountKeypadSelectionTest {
    private fun editing(amountMinor: Long) =
        AppState().apply {
            selectedTransactionAmountMinor = -amountMinor
            transactionAmount = formatAmount(amountMinor)
        }

    @Test
    fun openingTheKeypadSelectsTheAmountSoTypingReplacesIt() {
        val state = editing(4_000)
        val entry = TransactionAmountEntryState(keypadVisible = false)
        val actions = entry.keypadActions(state, editing = true) {}

        entry.showKeypad(4_000)
        assertTrue(entry.keypadVisible)
        assertTrue(entry.amountSelected)

        actions.onDigit(4)
        actions.onDigit(5)
        actions.onDecimal?.invoke()
        assertEquals("45.00", state.transactionAmount)
        assertFalse(entry.amountSelected)
    }

    @Test
    fun deletingInASelectedAmountTakesOneDigitOff() {
        val state = editing(4_000)
        val entry = TransactionAmountEntryState(keypadVisible = false)
        entry.showKeypad(4_000)

        entry.keypadActions(state, editing = true) {}.onDelete()

        assertEquals("4.00", state.transactionAmount)
        assertFalse(entry.amountSelected)
    }

    @Test
    fun aSumStartsFromTheSelectedAmountAndShowsWhileItWaits() {
        val state = editing(4_000)
        val entry = TransactionAmountEntryState(keypadVisible = false)
        val actions = entry.keypadActions(state, editing = true) {}
        entry.showKeypad(4_000)

        actions.onOperator("+")
        assertEquals("40.00 +", entry.pendingExpression(2) { state.formatAmount(it) })
        actions.onDecimal?.invoke()
        actions.onDigit(2)
        actions.onDigit(1)
        assertEquals("40.00 +", entry.pendingExpression(2) { state.formatAmount(it) })
        assertEquals("0.21", state.transactionAmount)

        actions.onEquals()
        assertEquals("40.21", state.transactionAmount)
        assertNull(entry.pendingExpression(2) { state.formatAmount(it) })
    }

    @Test
    fun anEmptyAmountOrAnOpenKeypadSelectsNothing() {
        val entry = TransactionAmountEntryState(keypadVisible = false)
        entry.showKeypad(0)
        assertFalse(entry.amountSelected)

        entry.showKeypad(4_000)
        assertFalse(entry.amountSelected)
    }

    @Test
    fun theSelectionSurvivesRecreation() {
        val entry = TransactionAmountEntryState(keypadVisible = false)
        entry.showKeypad(4_000)
        val scope = SaverScope { true }

        val saved = with(TransactionAmountEntryState.Saver) { scope.save(entry) }
        val restored = TransactionAmountEntryState.Saver.restore(checkNotNull(saved))

        assertEquals(true, restored?.amountSelected)
    }

    @Test
    fun aDecimalPointLaterInTheSumMakesEveryNumberADecimal() {
        val state = AppState().apply { transactionAmount = formatAmount(0) }
        val entry = TransactionAmountEntryState(keypadVisible = true)
        val actions = entry.keypadActions(state, editing = false) {}

        actions.onDigit(3)
        actions.onOperator("+")
        assertEquals("0.03 +", entry.pendingExpression(2) { state.formatAmount(it) })
        actions.onDecimal?.invoke()
        actions.onDigit(2)
        actions.onDigit(1)
        assertEquals("3.00 +", entry.pendingExpression(2) { state.formatAmount(it) })
        assertEquals("0.21", state.transactionAmount)

        actions.onEquals()
        assertEquals("3.21", state.transactionAmount)
    }

    @Test
    fun withoutAPointDigitsStayCentsAcrossTheSum() {
        val state = AppState().apply { transactionAmount = formatAmount(0) }
        val entry = TransactionAmountEntryState(keypadVisible = true)
        var done = false
        val actions = entry.keypadActions(state, editing = false) { done = true }

        listOf(1, 0, 0).forEach(actions.onDigit)
        actions.onOperator("×")
        actions.onOperator("+")
        assertEquals("1.00 +", entry.pendingExpression(2) { state.formatAmount(it) })
        listOf(2, 5, 0).forEach(actions.onDigit)
        actions.onDone()

        assertEquals("3.50", state.transactionAmount)
        assertTrue(done)
        assertNull(entry.pendingExpression(2) { state.formatAmount(it) })
    }

    @Test
    fun deleteAfterAnOperatorTakesTheOperatorBack() {
        val state = AppState().apply { transactionAmount = formatAmount(0) }
        val entry = TransactionAmountEntryState(keypadVisible = true)
        val actions = entry.keypadActions(state, editing = false) {}

        listOf(1, 2).forEach(actions.onDigit)
        actions.onOperator("+")
        listOf(3, 4).forEach(actions.onDigit)
        actions.onOperator("−")
        actions.onDelete()
        assertEquals("0.12 +", entry.pendingExpression(2) { state.formatAmount(it) })
        assertEquals("0.34", state.transactionAmount)

        actions.onDigit(5)
        actions.onEquals()
        assertEquals("3.57", state.transactionAmount)
    }

    @Test
    fun doneWaitsWhileTheSumCantBeWorkedOut() {
        val state = AppState().apply { transactionAmount = formatAmount(0) }
        val entry = TransactionAmountEntryState(keypadVisible = true)
        var done = false
        val actions = entry.keypadActions(state, editing = false) { done = true }

        actions.onDigit(5)
        actions.onOperator("÷")
        actions.onDigit(0)
        actions.onDone()

        assertFalse(done)
        assertEquals("0.05 ÷", entry.pendingExpression(2) { state.formatAmount(it) })
    }

    @Test
    fun aWaitingSumSurvivesRecreation() {
        val entry = TransactionAmountEntryState(keypadVisible = true)
        val state = AppState().apply { transactionAmount = formatAmount(0) }
        val actions = entry.keypadActions(state, editing = false) {}
        actions.onDigit(3)
        actions.onOperator("+")
        actions.onDecimal?.invoke()
        val scope = SaverScope { true }

        val saved = with(TransactionAmountEntryState.Saver) { scope.save(entry) }
        val restored = checkNotNull(TransactionAmountEntryState.Saver.restore(checkNotNull(saved)))

        assertEquals(entry.expression, restored.expression)
        assertEquals("3.00 +", restored.pendingExpression(2) { state.formatAmount(it) })
    }

    @Test
    fun reopeningTheKeypadCarriesOnAWaitingSum() {
        val state = AppState().apply { transactionAmount = formatAmount(0) }
        val entry = TransactionAmountEntryState(keypadVisible = true)
        val actions = entry.keypadActions(state, editing = false) {}
        actions.onDigit(3)
        actions.onOperator("+")
        entry.keypadVisible = false

        entry.showKeypad(3)

        assertEquals("0.03 +", entry.pendingExpression(2) { state.formatAmount(it) })
        assertFalse(entry.amountSelected)
    }
}
