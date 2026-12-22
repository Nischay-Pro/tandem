package app.tandemforactual.ui.core.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits

internal fun decodeScrollPositions(serialized: String?): Map<String, Int> =
    serialized
        ?.split('|')
        ?.mapNotNull { entry ->
            val delimiter = entry.lastIndexOf(':')
            if (delimiter < 1) {
                null
            } else {
                entry.substring(delimiter + 1).toIntOrNull()?.let { entry.substring(0, delimiter) to it }
            }
        }?.toMap()
        ?: emptyMap()

internal fun decodeLazyScrollPositions(serialized: String?): Map<String, Pair<Int, Int>> =
    serialized
        ?.split('|')
        ?.mapNotNull { entry ->
            val delimiter = entry.lastIndexOf(':')
            if (delimiter < 1) {
                null
            } else {
                val values = entry.substring(delimiter + 1).split(',', limit = 2)
                val index = values.getOrNull(0)?.toIntOrNull()?.takeIf { it >= 0 }
                val offset = values.getOrNull(1)?.toIntOrNull()?.takeIf { it >= 0 }
                if (index == null || offset == null) {
                    null
                } else {
                    entry.substring(0, delimiter) to (index to offset)
                }
            }
        }?.toMap()
        ?: emptyMap()

internal data class BudgetSelectionSnapshot(
    val budgetId: String,
    val name: String,
    val isEncrypted: Boolean,
)

/** Records whether the editor at [route] holds edits that back would lose. */
internal fun AppState.markUnsavedChanges(
    route: AppRoute,
    hasChanges: Boolean,
) {
    when {
        hasChanges -> unsavedChangesRoute = route
        unsavedChangesRoute == route -> unsavedChangesRoute = null
    }
}

internal fun routeHasUnsavedChanges(
    state: AppState,
    route: AppRoute?,
): Boolean = route != null && state.unsavedChangesRoute == route

internal fun transactionFormHasUnsavedChanges(
    state: AppState,
    route: AppRoute?,
): Boolean {
    val amount = state.parseAmountMinorUnits(state.transactionAmount)
    return when (route) {
        AppRoute.NEW_TRANSACTION -> newTransactionHasChanges(state, amount)
        AppRoute.EDIT_TRANSACTION -> editedTransactionHasChanges(state, amount)
        else -> false
    }
}

private fun newTransactionHasChanges(
    state: AppState,
    amount: Long?,
): Boolean =
    amount == null ||
        amount != 0L ||
        state.newTransactionAccountId != state.newTransactionInitialAccountId ||
        state.transactionAccount != state.newTransactionInitialAccountName ||
        state.transactionPayee.isNotBlank() ||
        state.newTransactionPayeeId.isNotBlank() ||
        state.transactionCategory.isNotBlank() ||
        state.newTransactionCategoryId.isNotBlank() ||
        state.transactionDate != state.newTransactionInitialDate ||
        state.transactionNotes.isNotBlank() ||
        state.transactionSplit != null ||
        state.transactionReceiptPhoto != null

private fun editedTransactionHasChanges(
    state: AppState,
    amount: Long?,
): Boolean =
    amount == null ||
        state.selectedTransactionAmountMinor?.let { amount != kotlin.math.abs(it) } != false ||
        state.transactionType !=
        transactionTypeForSelection(
            state.selectedTransactionIsTransfer,
            state.selectedTransactionAmountMinor,
        ) ||
        state.transactionNotes != state.selectedTransactionNotes ||
        editedTransactionPartiesChanged(state) ||
        state.transactionSplit != state.selectedTransactionSplit

private fun editedTransactionPartiesChanged(state: AppState): Boolean =
    state.newTransactionAccountId != state.selectedTransactionAccountId ||
        state.newTransactionPayeeId != state.selectedTransactionPayeeId ||
        state.newTransactionCategoryId != state.selectedTransactionCategoryId ||
        state.transactionDate != state.selectedTransactionDate ||
        state.transactionAccount != state.selectedTransactionAccountName ||
        state.transactionPayee != state.selectedTransactionPayeeName ||
        state.transactionCategory != state.selectedTransactionCategoryName

internal fun restoreTransactionFormBaseline(
    state: AppState,
    route: AppRoute?,
) {
    when (route) {
        AppRoute.NEW_TRANSACTION -> {
            state.transactionAmount = state.formatAmount(0)
            state.transactionAccount = state.newTransactionInitialAccountName
            state.newTransactionAccountId = state.newTransactionInitialAccountId
            state.transactionPayee = ""
            state.newTransactionPayeeId = ""
            state.transactionCategory = ""
            state.newTransactionCategoryId = ""
            state.transactionDate = state.newTransactionInitialDate
            state.transactionType = SPENDING
            state.transactionNotes = ""
            state.transactionSplit = null
            state.transactionReceiptPhoto = null
        }

        AppRoute.EDIT_TRANSACTION -> {
            state.selectedTransactionAmountMinor?.let { state.transactionAmount = state.formatAmount(kotlin.math.abs(it)) }
            state.transactionType = transactionTypeForSelection(state.selectedTransactionIsTransfer, state.selectedTransactionAmountMinor)
            state.transactionAccount = state.selectedTransactionAccountName
            state.newTransactionAccountId = state.selectedTransactionAccountId
            state.transactionPayee = state.selectedTransactionPayeeName
            state.newTransactionPayeeId = state.selectedTransactionPayeeId
            state.transactionCategory = state.selectedTransactionCategoryName
            state.newTransactionCategoryId = state.selectedTransactionCategoryId
            state.transactionDate = state.selectedTransactionDate
            state.transactionNotes = state.selectedTransactionNotes
            state.transactionSplit = state.selectedTransactionSplit
        }

        else -> {}
    }
}

/** Puts the shown transaction back under a closing new-transaction form that was opened over its details, such as Add again. */
internal fun restoreTransactionDetailUnderForm(state: AppState) {
    if (state.selectedTransactionIsLive && state.selectedTransactionRecordId.isNotBlank()) {
        restoreTransactionFormBaseline(state, AppRoute.EDIT_TRANSACTION)
    }
}

/** Starts a fresh new-transaction form after a save, keeping its account and date as the new starting point. */
internal fun startAnotherTransaction(state: AppState) {
    state.newTransactionInitialAccountId = state.newTransactionAccountId
    state.newTransactionInitialAccountName = state.transactionAccount
    state.newTransactionInitialDate = state.transactionDate
    restoreTransactionFormBaseline(state, AppRoute.NEW_TRANSACTION)
    state.transactionsAddedInARow += 1
}

private fun transactionTypeForSelection(
    isTransfer: Boolean,
    amountMinor: Long?,
): String =
    when {
        isTransfer -> TRANSFER
        (amountMinor ?: 0L) < 0 -> SPENDING
        else -> INCOME
    }
