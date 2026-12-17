package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits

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

internal fun canFinishReconciliation(
    statementBalanceMinor: Long?,
    differenceMinor: Long?,
    busy: Boolean,
): Boolean = !busy && statementBalanceMinor != null && differenceMinor == 0L

internal fun statementBalanceIsNegative(text: String): Boolean = text.trimStart().firstOrNull()?.let { it == '-' || it == '−' } == true

/** Flips the sign of a typed statement balance, keeping the digits as typed. */
internal fun toggleStatementBalanceSign(text: String): String {
    val unsigned = text.trimStart().trimStart('-', '−', '+')
    return if (statementBalanceIsNegative(text)) unsigned else "-$unsigned"
}
