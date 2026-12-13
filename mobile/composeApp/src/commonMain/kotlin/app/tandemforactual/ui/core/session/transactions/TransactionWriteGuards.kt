package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.recoverExpected

/**
 * Clears the last message, then refuses a write that read-only mode, [problem] or another person's budget cache stops,
 * saying why.
 */
internal suspend fun TransactionController.refuseTransactionWrite(
    wrongAccountMessage: UiText,
    problem: UiText? = null,
): Boolean {
    host.reportTransactionWriteMessage(null)
    if (host.refuseWriteInReadOnlyMode()) return true
    val message = problem ?: wrongAccountMessage.takeUnless { host.isCurrentIdentityCacheOwner() }
    if (message != null) host.reportTransactionWriteMessage(message)
    return message != null
}

/** Whether an edit can't start from this record: Actual deleted it, or it has no revision and isn't a queued new transaction. */
internal fun BudgetRecordEntity.isStaleEditBase(
    editingLocalCreate: Boolean,
    revision: String?,
): Boolean = remoteDeleted || (!editingLocalCreate && revision.isNullOrBlank())

/** Runs [write] while the transaction shows as saving; [failed] handles an expected failure, such as the device's store refusing it. */
internal suspend inline fun TransactionController.savingTransaction(
    write: () -> Boolean,
    failed: (Exception) -> Boolean,
): Boolean {
    host.markSavingTransaction(true)
    return try {
        recoverExpected(write, failed)
    } finally {
        host.markSavingTransaction(false)
    }
}
