package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.PARENT_ID_COLUMN
import app.tandemforactual.ui.core.PARENT_ID_FIELD
import app.tandemforactual.ui.core.SPLIT_CATEGORY
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue

/**
 * An account's transactions as its statement and Actual's reconcile see them: a split once, by its own total and tick, and
 * none of its parts, which follow it.
 */
internal fun reconcilableTransactions(
    records: List<BudgetRecordEntity>,
    items: List<TransactionItem>,
): List<TransactionItem> {
    val parts = records.filter(BudgetRecordEntity::isSplitPart).mapTo(HashSet()) { it.recordId }
    return items
        .filterNot { it.recordId in parts }
        .map { if (it.isSplitParent) it.copy(category = SPLIT_CATEGORY) else it }
}

private fun BudgetRecordEntity.isSplitPart(): Boolean {
    val body = recordBody() ?: return false
    return body.stringValue(PARENT_ID_FIELD) != null || body.stringValue(PARENT_ID_COLUMN) != null
}

internal fun reconcileTickedIds(
    transactions: List<TransactionItem>,
    clearedChoices: Map<String, Boolean>,
): Set<String> =
    transactions
        .mapNotNull { transaction ->
            transaction.recordId?.takeIf { clearedChoices[it] ?: (transaction.cleared == true) }
        }.toSet()

internal fun reconciliationClearedBalanceMinor(
    clearedBalanceMinor: Long,
    editableTransactions: List<TransactionItem>,
    selectedTransactionIds: Set<String>,
): Long {
    val editableClearedTotal = editableTransactions.filter { it.cleared == true }.sumOf(TransactionItem::amountMinorUnits)
    val selectedTotal = editableTransactions.filter { it.recordId in selectedTransactionIds }.sumOf(TransactionItem::amountMinorUnits)
    return clearedBalanceMinor - editableClearedTotal + selectedTotal
}

internal fun reconciliationDifferenceMinor(
    statementBalanceMinor: Long?,
    clearedBalanceMinor: Long?,
): Long? = if (statementBalanceMinor != null && clearedBalanceMinor != null) statementBalanceMinor - clearedBalanceMinor else null

/** A parsed statement balance written as other amounts are, with its thousands separators; text that doesn't parse stays as typed. */
internal fun AppState.formattedStatementBalance(text: String): String = parseAmountMinorUnits(text)?.let { formatAmount(it) } ?: text

/** A matching balance can be marked reconciled, and any other difference offered as one adjustment, up to the largest amount. */
internal fun canFinishReconciliation(
    statementBalanceMinor: Long?,
    differenceMinor: Long?,
    busy: Boolean,
): Boolean =
    !busy &&
        statementBalanceMinor != null &&
        differenceMinor != null &&
        differenceMinor in -MAX_TRANSACTION_AMOUNT_MINOR_UNITS..MAX_TRANSACTION_AMOUNT_MINOR_UNITS

internal fun statementBalanceIsNegative(text: String): Boolean = text.trimStart().firstOrNull()?.let { it == '-' || it == '−' } == true

/** Flips the sign of a typed statement balance, keeping the digits as typed. */
internal fun toggleStatementBalanceSign(text: String): String {
    val unsigned = text.trimStart().trimStart('-', '−', '+')
    return if (statementBalanceIsNegative(text)) unsigned else "-$unsigned"
}
