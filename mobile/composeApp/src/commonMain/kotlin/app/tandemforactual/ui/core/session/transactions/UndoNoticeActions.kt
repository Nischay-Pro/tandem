package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.DISCARDED_BY_USER_ERROR_CODE
import app.tandemforactual.ui.core.DISCARDED_STATUS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_undo

/**
 * "Undo" while the notice can undo its change, or the screen to go to when it can't. Deletes Actual may already have
 * aren't withdrawn here: once none is still waiting on this device ([deletesUndoable] false), Change history undoes them.
 */
internal fun undoNoticeActionLabel(
    notice: UndoNotice,
    deletesUndoable: Boolean = true,
): UiText? {
    val undoes = notice.undo != null || (notice.transactionIds.isNotEmpty() && deletesUndoable)
    val fallback = if (undoes) uiText(Res.string.session_undo) else undoNoticeRoute(notice, deletesUndoable)?.title?.let { uiText(it) }
    return notice.actionLabel ?: fallback
}

/** Where the notice's action leads instead of undoing: its own screen, or Change history for deletes already sent. */
internal fun undoNoticeRoute(
    notice: UndoNotice,
    deletesUndoable: Boolean,
): AppRoute? =
    notice.openRoute ?: AppRoute.CHANGE_HISTORY.takeIf { notice.undo == null && notice.transactionIds.isNotEmpty() && !deletesUndoable }

/** Whether any of the notice's deletes is still waiting on this device, so Undo can take it back without touching Actual. */
internal fun TransactionController.deletesUndoable(notice: UndoNotice): Boolean =
    notice.transactionIds.any { restorableDelete(host.pendingWrites, notice.budgetId, it) != null }

/** The write that undoing a delete reverses: the queued delete, or the unsent new transaction the delete discarded. */
internal fun restorableDelete(
    pendingWrites: List<OutboxOperationEntity>,
    budgetId: String,
    transactionId: String,
): OutboxOperationEntity? {
    val writes = pendingWrites.filter { it.budgetId == budgetId && it.recordType == TRANSACTION_RECORD && it.recordId == transactionId }
    return writes.lastOrNull { it.action == LocalWriteAction.DELETE.name && it.status == QUEUED_STATUS }
        ?: writes.lastOrNull {
            it.action == LocalWriteAction.CREATE.name && it.status == DISCARDED_STATUS && it.lastErrorCode == DISCARDED_BY_USER_ERROR_CODE
        }
}
