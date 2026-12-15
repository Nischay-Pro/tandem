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
    fun deletingASelectedAmountClearsIt() {
        val state = editing(4_000)
        val entry = TransactionAmountEntryState(keypadVisible = false)
        entry.showKeypad(4_000)

        entry.keypadActions(state, editing = true) {}.onDelete()

        assertEquals("0.00", state.transactionAmount)
        assertFalse(entry.amountSelected)
    }

    @Test
    fun aSumStartsFromTheSelectedAmountAndShowsWhileItWaits() {
        val state = editing(4_000)
        val entry = TransactionAmountEntryState(keypadVisible = false)
        val actions = entry.keypadActions(state, editing = true) {}
        entry.showKeypad(4_000)

        actions.onOperator("+")
        assertEquals("40.00 +", entry.pendingExpression { state.formatAmount(it) })
        actions.onDecimal?.invoke()
        actions.onDigit(2)
        actions.onDigit(1)
        assertEquals("40.00 +", entry.pendingExpression { state.formatAmount(it) })
        assertEquals("0.21", state.transactionAmount)

        actions.onEquals()
        assertEquals("40.21", state.transactionAmount)
        assertNull(entry.pendingExpression { state.formatAmount(it) })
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
}
