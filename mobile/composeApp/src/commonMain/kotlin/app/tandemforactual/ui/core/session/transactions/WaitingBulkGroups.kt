package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.WaitingBulkGroup
import app.tandemforactual.data.store.BulkGroupUndo
import app.tandemforactual.data.store.discardBulkGroup
import app.tandemforactual.data.store.waitingBulkGroups
import app.tandemforactual.ui.core.BULK_BATCH_SIZE
import app.tandemforactual.ui.core.WAITING_BULK_GROUPS_SHOWN
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_undo_kept
import app.tandemforactual.ui.generated.resources.session_bulk_undo_kept_title
import app.tandemforactual.ui.generated.resources.session_bulk_undo_not_restored
import app.tandemforactual.ui.generated.resources.session_bulk_undo_not_restored_title
import app.tandemforactual.ui.generated.resources.session_bulk_undo_partial
import app.tandemforactual.ui.generated.resources.session_bulk_undo_partial_title
import app.tandemforactual.ui.generated.resources.session_undo_change_failed
import app.tandemforactual.ui.generated.resources.sync_history_undo_done

/** The bulk actions with changes still waiting on this device, newest first. */
internal suspend fun TransactionController.waitingBulkGroups(budgetId: String): List<WaitingBulkGroup> =
    host.repository?.waitingBulkGroups(budgetId, WAITING_BULK_GROUPS_SHOWN).orEmpty()

/** Takes back the changes of bulk action [group] that haven't been sent, however long ago it ran. */
internal suspend fun TransactionController.undoWaitingBulkGroup(
    budgetId: String,
    group: String,
) {
    val repository = host.repository ?: return
    if (host.refuseWriteInReadOnlyMode()) return
    val result = expectedResult { repository.discardBulkGroup(budgetId, group, BULK_BATCH_SIZE) }.getOrNull()
    host.loadLocalRecords(budgetId)
    if (result == null) {
        showNotice(uiText(Res.string.session_undo_change_failed), budgetId, InlineMessageKind.ERROR)
        return
    }
    if (!showBulkUndoResult(budgetId, result)) showNotice(uiText(Res.string.sync_history_undo_done), budgetId, InlineMessageKind.SUCCESS)
}

/** Says what an undo could not take back; false when it took everything back. */
internal fun TransactionController.showBulkUndoResult(
    budgetId: String,
    result: BulkGroupUndo,
): Boolean {
    val (title, detail) =
        when {
            result.sent > 0 -> Res.string.session_bulk_undo_partial_title to Res.string.session_bulk_undo_partial
            result.notRestored > 0 -> Res.string.session_bulk_undo_not_restored_title to Res.string.session_bulk_undo_not_restored
            result.kept > 0 -> Res.string.session_bulk_undo_kept_title to Res.string.session_bulk_undo_kept
            else -> return false
        }
    showSaveNotice(budgetId, uiText(title), uiText(detail), InlineMessageKind.WARNING, null)
    return true
}
