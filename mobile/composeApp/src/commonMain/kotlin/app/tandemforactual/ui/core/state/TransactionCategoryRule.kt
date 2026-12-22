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

/** The other budget account [payeeId] moves money to, by name, or null when it pays anyone else. */
internal fun budgetTransferName(
    payeeId: String?,
    accounts: List<BudgetRecordEntity>,
    payees: List<BudgetRecordEntity>,
): String? {
    val payee = payees.firstOrNull { it.recordId == payeeId }
    if (payee == null || transactionTakesCategory(null, payeeId, accounts, payees)) return null
    val accountId = payee.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN)
    return accounts.firstOrNull { it.recordId == accountId }?.recordName().orEmpty()
}
