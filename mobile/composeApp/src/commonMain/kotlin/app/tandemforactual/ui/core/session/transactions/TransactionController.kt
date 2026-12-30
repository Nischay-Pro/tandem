package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNDO_NOTICE_STACK_LIMIT
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.readOnlyNotice
import app.tandemforactual.ui.core.session.transactions.TransactionController
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/** Creating, updating and deleting transactions, with undo for deletes. */
internal class TransactionController(
    internal val host: SessionHost,
    /** Runs after each batch of a bulk action, so a test can change the world between two batches. */
    internal val betweenBulkBatches: suspend () -> Unit = {},
) {
    /** Entries saved without waiting, whose notice is still due should Actual turn one down, while the app runs. */
    internal var noticeDue by mutableStateOf(emptySet<String>())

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
        pushUndoNotice { UndoNotice(it, message, budgetId, emptySet(), undo = undo, actionLabel = actionLabel) }
    }

    /** The undo notice for a change still on its way to Actual: its countdown waits while [applying] says so. */
    fun showApplyingUndoNotice(
        message: UiText,
        budgetId: String,
        applying: () -> Boolean,
        undo: suspend () -> Unit,
    ) {
        pushUndoNotice { UndoNotice(it, message, budgetId, emptySet(), undo = undo, applying = applying) }
    }

    /** A short message in the undo notice's place, with no action. */
    fun showNotice(
        message: UiText,
        budgetId: String,
        kind: InlineMessageKind,
        onClose: (suspend () -> Unit)? = null,
    ): Long = pushUndoNotice { UndoNotice(it, message, budgetId, emptySet(), kind = kind, onClose = onClose) }

    /** Confirms a saved transaction in a notice and clears the form's banner, which only ever holds problems. */
    fun confirmTransactionSaved(
        budgetId: String,
        message: UiText,
        kind: InlineMessageKind,
    ): Long {
        host.reportTransactionWriteMessage(null)
        return showNotice(message, budgetId, kind)
    }

    /** Shows a short confirmation in the same place as the undo notice, with nothing to undo. */
    fun showSaveNotice(
        budgetId: String,
        title: UiText?,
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
        if (id == TURNED_DOWN_NOTICE_ID) {
            val turnedDown = host.pendingWrites.filter { it.status == REJECTED_STATUS }
            turnedDown.forEach { dropDueNotice(it.operationId) }
        }
        liveNotices.update { notices -> notices.filterNot { it.id == id } }
    }

    /** Adds a notice in front of the live ones, dropping the oldest timed one past [UNDO_NOTICE_STACK_LIMIT]. */
    internal fun pushUndoNotice(build: (id: Long) -> UndoNotice): Long {
        val notice = build(noticeIds.updateAndGet { it + 1 })
        liveNotices.update { notices ->
            val added = notices + notice
            val timed = added.filter { it.onClose == null }.takeLast(UNDO_NOTICE_STACK_LIMIT)
            added.filter { it.onClose != null || it in timed }
        }
        return notice.id
    }

    /** The notices whose Undo is working, so a second tap does nothing and the countdown waits. */
    internal val undoing = UndoingNotices()

    /** Keeps the notice, now for [transactionIds] only, so Undo can be tried again for what is left. */
    internal fun keepUndoNotice(
        id: Long,
        transactionIds: Set<String>,
    ) {
        liveNotices.update { notices ->
            notices.map { notice -> if (notice.id == id) notice.copy(transactionIds = transactionIds, deleteGroup = null) else notice }
        }
    }

    internal val liveNotices = MutableStateFlow<List<UndoNotice>>(emptyList())

    /** The live notices, oldest first, for the shell to collect. */
    val undoNoticeFlow: StateFlow<List<UndoNotice>> = liveNotices

    /** The live notices, oldest first. */
    val undoNotices: List<UndoNotice> get() = liveNotices.value

    /** The newest live notice, in front of the others. */
    val undoNotice: UndoNotice? get() = undoNotices.lastOrNull()

    private val noticeIds = MutableStateFlow(0L)
}
