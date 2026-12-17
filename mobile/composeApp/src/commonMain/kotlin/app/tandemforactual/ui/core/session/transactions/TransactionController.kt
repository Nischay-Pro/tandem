package app.tandemforactual.ui.core.session.transactions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.ui.core.UNDO_NOTICE_STACK_LIMIT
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
        pushUndoNotice { UndoNotice(it, message, budgetId, emptySet(), undo, actionLabel = actionLabel) }
    }

    /** The undo notice for a change still on its way to Actual: its countdown waits while [applying] says so. */
    fun showApplyingUndoNotice(
        message: UiText,
        budgetId: String,
        applying: () -> Boolean,
        undo: suspend () -> Unit,
    ) {
        pushUndoNotice { UndoNotice(it, message, budgetId, emptySet(), undo, applying = applying) }
    }

    /** A short message in the undo notice's place, with no action. */
    fun showNotice(
        message: UiText,
        budgetId: String,
        kind: InlineMessageKind,
    ) {
        pushUndoNotice { UndoNotice(it, message, budgetId, emptySet(), kind = kind) }
    }

    /** Shows a short confirmation in the same place as the undo notice, with nothing to undo. */
    fun showSaveNotice(
        budgetId: String,
        title: UiText,
        message: UiText,
        kind: InlineMessageKind,
        detail: UiText?,
    ) {
        pushUndoNotice { UndoNotice(it, message, budgetId, emptySet(), title = title, kind = kind, detail = detail) }
    }

    /** Says a change wasn't saved because the budget is read-only, offering the setting when it can be turned off. */
    fun showReadOnlyNotice(reason: ReadOnlyReason) {
        pushUndoNotice { readOnlyNotice(it, reason) }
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
        undoNotices = undoNotices.filterNot { it.id == id }
    }

    /** Adds a notice in front of the live ones, dropping the oldest past [UNDO_NOTICE_STACK_LIMIT]. */
    internal fun pushUndoNotice(build: (id: Long) -> UndoNotice) {
        undoNoticeCount += 1
        undoNotices = (undoNotices + build(undoNoticeCount)).takeLast(UNDO_NOTICE_STACK_LIMIT)
    }

    /** The live notices, oldest first. */
    var undoNotices by mutableStateOf<List<UndoNotice>>(emptyList())
        private set

    /** The newest live notice, in front of the others. */
    val undoNotice: UndoNotice? get() = undoNotices.lastOrNull()

    private var undoNoticeCount = 0L
}
