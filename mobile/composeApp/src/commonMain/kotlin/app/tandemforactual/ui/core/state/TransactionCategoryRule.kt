package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.transactionTakesCategory
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN

/** Whether [payeeId] moves money to another account. */
internal fun isTransferPayee(
    payeeId: String?,
    payees: List<BudgetRecordEntity>,
): Boolean = payees.firstOrNull { it.recordId == payeeId }?.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN) != null

/** Whether a transaction in [accountId] with [payeeId], which may be a transfer payee, has a category in Actual. */
internal fun transactionTakesCategory(
    accountId: String?,
    payeeId: String?,
    accounts: List<BudgetRecordEntity>,
    payees: List<BudgetRecordEntity>,
): Boolean {
    fun offBudget(id: String?) = accounts.firstOrNull { it.recordId == id }?.recordBody().isOffBudgetAccount()
    val transferTo = payees.firstOrNull { it.recordId == payeeId }?.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN)
    return transactionTakesCategory(offBudget(accountId), transferTo?.let(::offBudget))
}
