package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.transactionTypeForSelection

/** The selected transaction as last saved, and whether "Saved" feedback is showing. */
internal class EditTransactionBaseline(
    state: AppState,
) {
    var originalAmountMinor by mutableStateOf(state.selectedTransactionAmountMinor)
    var originalTransactionType by mutableStateOf(
        transactionTypeForSelection(state.selectedTransactionIsTransfer, state.selectedTransactionAmountMinor),
    )
    var originalNotes by mutableStateOf(state.selectedTransactionNotes)
    var savedFeedback by mutableStateOf(false)

    fun hasChanges(
        state: AppState,
        parsedAmount: Long?,
    ): Boolean {
        val baselineAmount = originalAmountMinor?.let { kotlin.math.abs(it) }
        return parsedAmount != baselineAmount ||
            state.transactionType != originalTransactionType ||
            state.transactionNotes != originalNotes ||
            state.newTransactionAccountId != state.selectedTransactionAccountId ||
            state.newTransactionPayeeId != state.selectedTransactionPayeeId ||
            state.newTransactionCategoryId != state.selectedTransactionCategoryId ||
            state.transactionDate != state.selectedTransactionDate ||
            state.transactionSplit != state.selectedTransactionSplit
    }

    fun markSaved(state: AppState) {
        originalAmountMinor = state.selectedTransactionAmountMinor
        originalTransactionType = state.transactionType
        originalNotes = state.selectedTransactionNotes
        savedFeedback = true
    }
}
