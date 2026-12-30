package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.ForeignFeeSplit
import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.saveForeignTransactionFee
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import kotlinx.coroutines.launch

/** What the fee questions hold between taps: which is open, the remember choice, and the save waiting on them. */
internal class ForeignFeeChoice {
    var asking by mutableStateOf(false)
    var rememberChoice by mutableStateOf(true)
    var pickingCategory by mutableStateOf(false)
    var pending: (() -> Unit)? = null

    /** The card's terms as this editor last saved them, ahead of the saved record coming back. */
    var savedCard: ForeignTransactionFee? = null

    /** The split this editor made for the fee, so it can be made again or taken back. */
    var feeSplit: TransactionSplitDraft? = null
}

/**
 * Settles how a new transaction records its foreign transaction fee before it is saved: asks the first time a card has
 * no choice, picks the fee's category for its own line, and splits the fee into that line.
 */
internal class ForeignFeeSave(
    val choice: ForeignFeeChoice,
    val state: AppState,
    val form: ForeignAmountForm,
    val categories: () -> List<LiveCategorySummary>,
    private val offBudget: Boolean,
    private val saveCard: (ForeignTransactionFee) -> Unit,
) {
    /** Runs [proceed] once the fee's recording is settled, asking first when it isn't. */
    fun beforeSave(proceed: () -> Unit) {
        val applies = form.splitsFee && !offBudget && state.transactionType != TRANSFER && form.foreign != null && form.entry.feeMinor > 0
        if (!applies) return proceed()
        when (form.feeSplit) {
            ForeignFeeSplit.UNSET -> {
                choice.pending = proceed
                choice.rememberChoice = true
                choice.asking = true
            }

            ForeignFeeSplit.INCLUDED -> {
                if (choice.feeSplit != null && state.transactionSplit == choice.feeSplit) state.transactionSplit = null
                choice.feeSplit = null
                proceed()
            }

            ForeignFeeSplit.SEPARATE -> {
                separate(proceed)
            }
        }
    }

    /** The answer to the first-time question, kept for the card when the person asks to remember it. */
    fun answer(split: ForeignFeeSplit) {
        choice.asking = false
        form.entry.splitOverride = split
        if (choice.rememberChoice) save(card().copy(split = split))
        val proceed = choice.pending ?: return
        choice.pending = null
        beforeSave(proceed)
    }

    /** The fee category picked for the card, then the save goes on; null leaves the save for later. */
    fun pickCategory(categoryId: String?) {
        choice.pickingCategory = false
        val proceed = choice.pending
        choice.pending = null
        if (categoryId == null) return
        save(card().copy(categoryId = categoryId))
        addFeeLine(categoryId)
        proceed?.invoke()
    }

    fun cancel() {
        choice.asking = false
        choice.pending = null
    }

    private fun separate(proceed: () -> Unit) {
        val categoryId = card().categoryId
        if (categoryId == null) {
            choice.pending = proceed
            choice.pickingCategory = true
            return
        }
        addFeeLine(categoryId)
        proceed()
    }

    /** Splits the amount into the purchase in the form's category and the fee in [categoryId]; a split the person made stays. */
    private fun addFeeLine(categoryId: String) {
        val current = state.transactionSplit
        if (current != null && current != choice.feeSplit) return
        val purchaseCategory = state.newTransactionCategoryId.takeIf { it.isNotBlank() } ?: return
        val total = state.parseAmountMinorUnits(state.transactionAmount) ?: return
        val fee = form.entry.feeMinor
        if (total <= fee) return
        val name = categories().firstOrNull { it.id == categoryId }?.name.orEmpty()
        val split =
            TransactionSplitDraft(
                listOf(
                    SplitLine(1, state.formatAmount(total - fee), purchaseCategory, state.transactionCategory),
                    SplitLine(2, state.formatAmount(fee), categoryId, name),
                ),
            )
        state.transactionSplit = split
        choice.feeSplit = split
    }

    private fun card(): ForeignTransactionFee {
        val accountId = state.newTransactionAccountId
        return choice.savedCard?.takeIf { it.accountId == accountId }
            ?: form.entry.cardFee?.takeIf { it.accountId == accountId }
            ?: ForeignTransactionFee(accountId, 0, 0L, ForeignFeeSplit.UNSET, null)
    }

    private fun save(card: ForeignTransactionFee) {
        choice.savedCard = card
        saveCard(card)
    }
}

/** The fee questions for the new transaction under [key], saving the card's choices to its planning record. */
@Composable
internal fun rememberForeignFeeSave(
    state: AppState,
    mobileSession: TandemMobileSession,
    form: ForeignAmountForm,
    offBudget: Boolean,
    categories: () -> List<LiveCategorySummary>,
): ForeignFeeSave {
    val choice = remember(state.transactionsAddedInARow) { ForeignFeeChoice() }
    val scope = rememberCoroutineScope()
    return ForeignFeeSave(choice, state, form, categories, offBudget) { card ->
        scope.launch {
            mobileSession.finishing(state.selectedBudgetId) { budget -> mobileSession.planning.saveForeignTransactionFee(budget, card) }
        }
    }
}
