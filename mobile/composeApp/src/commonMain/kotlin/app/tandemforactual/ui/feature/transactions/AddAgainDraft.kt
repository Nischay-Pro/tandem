package app.tandemforactual.ui.feature.transactions
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LoadedSplit
import app.tandemforactual.ui.core.state.TransactionSplitDraft

/** A past transaction copied into a new one dated today; a split keeps every part, as Actual's duplicate does. */
internal data class AddAgainDraft(
    val accountId: String,
    val payeeId: String,
    val payeeName: String,
    val categoryId: String,
    val categoryName: String,
    val amountMinor: Long,
    val notes: String,
    val split: TransactionSplitDraft? = null,
    val transfer: Boolean = false,
)

/**
 * The shown transaction as a draft, or its whole [split] when it is one, naming another payee by [payeeName]. A transfer
 * is added again from the account it left, as the form always sends money out. A split with a transfer part isn't added
 * again: Tandem can't create a transfer inside a split.
 */
internal fun AppState.addAgainDraft(
    split: LoadedSplit? = null,
    payeeName: (String) -> String? = { null },
    transferPayee: (String) -> Boolean = { false },
): AddAgainDraft? {
    val amount = split?.parent?.amountMinor ?: selectedTransactionAmountMinor ?: return null
    if (selectedTransactionRecordId.isBlank()) return null
    if (selectedTransactionIsTransfer && (split != null || amount >= 0)) return null
    if (split?.lines.orEmpty().any { line -> line.payeeId?.let(transferPayee) == true }) return null
    val payeeId = if (split == null) selectedTransactionPayeeId else split.parent.payeeId.orEmpty()
    val shownPayee = selectedTransactionPayeeName.ifBlank { transactionPayee }
    return AddAgainDraft(
        accountId = selectedTransactionAccountId,
        payeeId = payeeId,
        payeeName = if (payeeId == selectedTransactionPayeeId) shownPayee else payeeName(payeeId).orEmpty(),
        categoryId = if (split == null) selectedTransactionCategoryId else "",
        categoryName = if (split == null) selectedTransactionCategoryName.ifBlank { transactionCategory } else "",
        amountMinor = amount,
        notes = if (split == null) selectedTransactionNotes else split.parent.notes.orEmpty(),
        split = split?.let { loaded -> TransactionSplitDraft(loaded.lines.map { it.copy(id = null) }) },
        transfer = selectedTransactionIsTransfer,
    )
}

internal fun AppState.applyAddAgain(draft: AddAgainDraft) {
    transactionAmount = formatAmount(kotlin.math.abs(draft.amountMinor))
    transactionType =
        when {
            draft.transfer -> TRANSFER
            draft.amountMinor < 0 -> SPENDING
            else -> INCOME
        }
    newTransactionPayeeId = draft.payeeId
    transactionPayee = draft.payeeName
    newTransactionCategoryId = draft.categoryId
    transactionCategory = draft.categoryName
    transactionNotes = draft.notes
    transactionSplit = draft.split
}
