package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.notOwnerMessage
import app.tandemforactual.ui.core.session.recoverExpected

internal suspend fun TransactionController.refuseTransactionWrite(
    wrongAccountMessage: UiText,
    problem: UiText? = null,
): Boolean {
    host.reportTransactionWriteMessage(null)
    if (host.refuseWriteInReadOnlyMode()) return true
    val message = problem ?: wrongAccountMessage.takeUnless { host.isCurrentIdentityCacheOwner() }?.let { host.notOwnerMessage(it) }
    if (message != null) host.reportTransactionWriteMessage(message)
    return message != null
}

internal fun BudgetRecordEntity.isStaleEditBase(
    editingLocalCreate: Boolean,
    revision: String?,
): Boolean = remoteDeleted || (!editingLocalCreate && revision.isNullOrBlank())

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
