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
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_undo

/** "Undo" for a notice that can take its change back, else the screen it opens. A delete is undone whether or not it has been sent. */
internal fun undoNoticeActionLabel(notice: UndoNotice): UiText? {
    val undoes = notice.undo != null || notice.transactionIds.isNotEmpty() || notice.deleteGroup != null
    val fallback = if (undoes) uiText(Res.string.session_undo) else notice.openRoute?.title?.let { uiText(it) }
    return notice.actionLabel ?: fallback
}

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
