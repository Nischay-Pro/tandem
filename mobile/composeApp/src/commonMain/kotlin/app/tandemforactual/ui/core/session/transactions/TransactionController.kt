package app.tandemforactual.ui.core.session.transactions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.readOnlyNotice
import app.tandemforactual.ui.core.session.transactions.TransactionController
import app.tandemforactual.ui.design.feedback.InlineMessageKind

/** Creating, updating and deleting transactions, with undo for deletes. */
internal class TransactionController(
    internal val host: SessionHost,
) {
    /** Shows the shared undo notice for any action, so every undo in the app looks and behaves the same. */
    fun showUndoNotice(
        message: UiText,
        budgetId: String,
        undo: suspend () -> Unit,
    ) = showUndoNotice(message, budgetId, null, undo)

    /** The undo notice with its own action, such as Redo after an undo. */
    fun showUndoNotice(
        message: UiText,
        budgetId: String,
        actionLabel: UiText?,
        undo: suspend () -> Unit,
    ) {
        undoNoticeCount += 1
        undoNotice = UndoNotice(undoNoticeCount, message, budgetId, emptySet(), undo, actionLabel = actionLabel)
    }

    /** A short message in the undo notice's place, with no action. */
    fun showNotice(
        message: UiText,
        budgetId: String,
        kind: InlineMessageKind,
    ) {
        undoNoticeCount += 1
        undoNotice = UndoNotice(undoNoticeCount, message, budgetId, emptySet(), kind = kind)
    }

    /** Shows a short confirmation in the same place as the undo notice, with nothing to undo. */
    fun showSaveNotice(
        budgetId: String,
        title: UiText,
        message: UiText,
        kind: InlineMessageKind,
        detail: UiText?,
    ) {
        undoNoticeCount += 1
        undoNotice = UndoNotice(undoNoticeCount, message, budgetId, emptySet(), title = title, kind = kind, detail = detail)
    }

    /** Says a change wasn't saved because the budget is read-only, offering the setting when it can be turned off. */
    fun showReadOnlyNotice(reason: ReadOnlyReason) {
        undoNoticeCount += 1
        undoNotice = readOnlyNotice(undoNoticeCount, reason)
    }

    /** Takes back the notice's change, unless the budget is read-only: the central guard refuses it with its own notice. */
    suspend fun runUndo(notice: UndoNotice) {
        if (host.refuseWriteInReadOnlyMode()) return
        val undo = notice.undo
        if (undo == null) {
            undoTransactionDeletes(notice)
        } else {
            dismissUndoNotice(notice.id)
            undo()
        }
    }

    fun dismissUndoNotice(id: Long) {
        if (undoNotice?.id == id) undoNotice = null
    }

    var undoNotice by mutableStateOf<UndoNotice?>(null)
        internal set

    internal var undoNoticeCount = 0L
}
