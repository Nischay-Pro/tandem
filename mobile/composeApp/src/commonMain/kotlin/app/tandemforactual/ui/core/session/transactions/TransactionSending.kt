package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ReplacedWriteGoneException
import app.tandemforactual.data.store.findCurrentWrite
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_transaction_add_rejected
import app.tandemforactual.ui.generated.resources.session_transaction_added
import app.tandemforactual.ui.generated.resources.session_transaction_already_replaced
import app.tandemforactual.ui.generated.resources.session_transaction_save_unconfirmed
import app.tandemforactual.ui.generated.resources.session_transactions_need_decision
import app.tandemforactual.ui.generated.resources.sync_review
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Stands for the one lasting notice; counted notices start at 1. */
internal const val TURNED_DOWN_NOTICE_ID = 0L

/** The save is done once the device holds it; the send goes on in the session, whatever the network does. */
internal fun TransactionController.sendNewTransaction(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    encryptionPassword: String?,
    operationId: String,
    notice: Long?,
) {
    host.sessionScope.launch {
        recoverExpected({
            host.synchronize(budgetId, encryptionPassword)
            val status = localRepository.findCurrentWrite(operationId)?.status
            host.loadLocalRecords(budgetId)
            reportNewTransactionSent(budgetId, operationId, status, notice)
        }) { }
    }
}

/**
 * What the send changed about a save already confirmed. Success rewords the waiting notice where it is, and one already
 * gone stays gone; a problem takes its place, so there is never a second notice.
 */
private fun TransactionController.reportNewTransactionSent(
    budgetId: String,
    operationId: String,
    status: String?,
    notice: Long?,
) {
    when (status) {
        COMMITTED_STATUS -> {
            val added = uiText(Res.string.session_transaction_added)
            liveNotices.update { notices ->
                notices.map { if (it.id == notice) it.copy(message = added, kind = InlineMessageKind.SUCCESS) else it }
            }
        }

        REJECTED_STATUS -> {
            notice?.let(::dismissUndoNotice)
        }

        CONFLICT_STATUS, UNCERTAIN_STATUS -> {
            notice?.let(::dismissUndoNotice)
            showNotice(newTransactionSaveMessage(status, null), budgetId, InlineMessageKind.ERROR)
        }
    }
}

/**
 * One notice for the entries turned down after their form closed, for as long as they wait for a decision: whatever
 * resolves one takes it out.
 */
internal fun TransactionController.turnedDownNotice(
    budgetId: String,
    writes: List<OutboxOperationEntity>,
): UndoNotice? {
    val waiting = writes.filter { it.budgetId == budgetId && it.status == REJECTED_STATUS && it.operationId in noticeDue }
    if (waiting.isEmpty()) return null
    val only = waiting.singleOrNull()
    return UndoNotice(
        TURNED_DOWN_NOTICE_ID,
        if (only != null) {
            uiText(Res.string.session_transaction_add_rejected)
        } else {
            pluralUiText(Res.plurals.session_transactions_need_decision, waiting.size, waiting.size)
        },
        budgetId,
        emptySet(),
        kind = InlineMessageKind.ERROR,
        openRoute = if (only != null) AppRoute.UNCERTAIN_WRITE else AppRoute.PENDING_CHANGES,
        actionLabel = uiText(Res.string.sync_review),
        // Closing it needs nothing more: dismissing it forgets the entries.
        onClose = {},
        openWriteId = only?.operationId,
    )
}

internal fun newTransactionStoreFailure(error: Exception): UiText =
    if (error is ReplacedWriteGoneException) {
        uiText(Res.string.session_transaction_already_replaced)
    } else {
        localStorageFailureMessage(error, uiText(Res.string.session_transaction_save_unconfirmed))
    }

/** No notice is due for this entry any more, should it be turned down or already have been. */
internal fun TransactionController.dropDueNotice(operationId: String) {
    noticeDue -= operationId
}
