package app.tandemforactual.ui.feature.transactions

import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.templates.AmountKeypadActions
import app.tandemforactual.ui.design.templates.finishAmountSum
import app.tandemforactual.ui.design.templates.keypadActions
import app.tandemforactual.ui.feature.transactions.components.amountTarget
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_amount_below_zero
import app.tandemforactual.ui.generated.resources.transactions_amount_now_income
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A sum that comes out below zero is never shown with its sign dropped: the type flips or the amount is refused. */
class NegativeAmountResultTest {
    private fun state(type: String) =
        AppState().apply {
            transactionAmount = formatAmount(0)
            transactionType = type
        }

    private fun AmountKeypadActions.typeSum(
        first: String,
        operator: String,
        second: String,
    ) {
        first.forEach { if (it == '.') onDecimal?.invoke() else onDigit(it.digitToInt()) }
        onOperator(operator)
        second.forEach { if (it == '.') onDecimal?.invoke() else onDigit(it.digitToInt()) }
    }

    private fun finishSum(
        state: AppState,
        entry: AmountEntryState,
        first: String = "12.00",
        second: String = "20.00",
    ): Boolean {
        val target = state.amountTarget(editing = false)
        entry.keypadActions(target) {}.typeSum(first, "−", second)
        return entry.finishAmountSum(target)
    }

    @Test
    fun aNegativeResultInSpendingBecomesIncomeWithTheAmountTyped() {
        val state = state(SPENDING)
        val entry = AmountEntryState(keypadVisible = true)

        assertTrue(finishSum(state, entry))

        assertEquals(INCOME, state.transactionType)
        assertEquals("8.00", state.transactionAmount)
        assertEquals(uiText(Res.string.transactions_amount_now_income), entry.amountEntryNote)
        assertNull(entry.amountEntryMessage)
    }

    @Test
    fun doneKeepsTheKeypadForTheNoteAndTheNextDoneCloses() {
        val state = state(SPENDING)
        val entry = AmountEntryState(keypadVisible = true)
        var closed = 0
        val actions = entry.keypadActions(state.amountTarget(editing = false)) { closed++ }
        actions.typeSum("12.00", "−", "20.00")

        actions.onDone()
        assertEquals(0, closed)
        assertEquals(uiText(Res.string.transactions_amount_now_income), entry.amountEntryNote)

        actions.onDone()
        assertEquals(1, closed)
        assertNull(entry.amountEntryNote)
    }

    @Test
    fun theNoteIsInformationAndGoesWhenTheNextKeyIsPressed() {
        val state = state(SPENDING)
        val entry = AmountEntryState(keypadVisible = true)
        val target = state.amountTarget(editing = false)
        assertTrue(finishSum(state, entry))

        entry.keypadActions(target) {}.onDigit(5)

        assertNull(entry.amountEntryNote)
        assertNull(entry.amountEntryMessage)
    }

    @Test
    fun aRefusedNegativeResultLeavesNoNote() {
        val state = state(TRANSFER)
        val entry = AmountEntryState(keypadVisible = true)

        assertFalse(finishSum(state, entry))

        assertNull(entry.amountEntryNote)
    }

    @Test
    fun aNegativeResultInIncomeBecomesSpending() {
        val state = state(INCOME)

        assertTrue(finishSum(state, AmountEntryState(keypadVisible = true)))

        assertEquals(SPENDING, state.transactionType)
        assertEquals("8.00", state.transactionAmount)
    }

    @Test
    fun aResultAboveZeroKeepsTheType() {
        val state = state(SPENDING)

        assertTrue(finishSum(state, AmountEntryState(keypadVisible = true), first = "20.00", second = "12.00"))

        assertEquals(SPENDING, state.transactionType)
        assertEquals("8.00", state.transactionAmount)
    }

    @Test
    fun aTransferRefusesANegativeResultAndSaysWhy() {
        val state = state(TRANSFER)
        val entry = AmountEntryState(keypadVisible = true)

        assertFalse(finishSum(state, entry))

        assertEquals(TRANSFER, state.transactionType)
        assertEquals(uiText(Res.string.transactions_amount_below_zero), entry.amountEntryMessage)
        assertTrue(entry.expression.operands.isNotEmpty())
    }

    @Test
    fun aSplitTotalRefusesANegativeResultAndKeepsItsType() {
        val state = state(SPENDING).apply { transactionSplit = TransactionSplitDraft(listOf(SplitLine(1))) }
        val entry = AmountEntryState(keypadVisible = true)

        assertFalse(finishSum(state, entry))

        assertEquals(SPENDING, state.transactionType)
        assertEquals(uiText(Res.string.transactions_amount_below_zero), entry.amountEntryMessage)
    }
}
