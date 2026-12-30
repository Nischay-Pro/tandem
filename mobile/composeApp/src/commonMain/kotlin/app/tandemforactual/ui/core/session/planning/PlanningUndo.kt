package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.planning.PlanningHistory
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_change_redone
import app.tandemforactual.ui.generated.resources.planning_change_undone
import app.tandemforactual.ui.generated.resources.session_redo
import app.tandemforactual.ui.generated.resources.session_undo
import app.tandemforactual.ui.generated.resources.session_undo_change_failed
import app.tandemforactual.ui.generated.resources.sync_history_undo_nothing
import kotlinx.coroutines.withContext

private const val HISTORY_LIMIT = 50

/** The budget's recent planning changes for Change history, or null when they can't be read. */
internal suspend fun PlanningController.changeHistory(budgetId: String): PlanningHistory? =
    expectedResult { planningStore(budgetId)?.history(HISTORY_LIMIT) }.getOrNull()

/** Undoes one planning change from Change history by writing the earlier values as new changes; null when it couldn't. */
internal suspend fun PlanningController.undoChange(
    budgetId: String,
    changeId: String,
): UndoResult? {
    val store = writableStore(budgetId) ?: return null
    return expectedResult { store.undo(changeId) }.getOrNull()
}

/**
 * Runs a planning [save] and offers the same undo notice as a budget edit. Undoing writes the earlier values as new,
 * synced changes, and the notice then offers to redo them. False when nothing was saved.
 */
internal suspend fun TandemMobileSession.savePlanningWithUndo(
    budgetId: String,
    message: UiText,
    save: suspend () -> Boolean,
): Boolean =
    finishing(budgetId) { _ ->
        val mark = planning.writableStore(budgetId)?.changeMark()
        val saved = mark != null && save()
        if (saved) offerPlanningUndo(budgetId, checkNotNull(mark), message, redo = false)
        saved
    }

/**
 * Runs a planning [delete] and offers [restore] as its undo, since deleting a private record leaves no history to
 * revert. When [delete] says it did not finish, [failure] is shown instead and nothing is offered.
 */
internal suspend fun TandemMobileSession.deletePlanningWithUndo(
    budgetId: String,
    message: UiText,
    failure: UiText,
    delete: suspend () -> Boolean,
    restore: suspend () -> Unit,
): Boolean =
    // A refused delete already says [failure].
    finishing(budgetId, failed = { false }) { _ ->
        val writable = planning.writableStore(budgetId) != null
        val deleted = writable && delete()
        if (deleted) {
            offerRecordUndo(budgetId, message, RecordUndo(delete, restore), redo = false)
        } else if (writable) {
            transactions.showNotice(failure, budgetId, InlineMessageKind.ERROR)
        }
        deleted
    }

private class RecordUndo(
    val delete: suspend () -> Boolean,
    val restore: suspend () -> Unit,
)

private fun TandemMobileSession.offerRecordUndo(
    budgetId: String,
    message: UiText,
    record: RecordUndo,
    redo: Boolean,
) {
    val label = uiText(if (redo) Res.string.session_redo else Res.string.session_undo)
    transactions.showUndoNotice(message, budgetId, label) {
        if (redo) record.delete() else record.restore()
        val done = uiText(if (redo) Res.string.planning_change_redone else Res.string.planning_change_undone)
        offerRecordUndo(budgetId, done, record, redo = !redo)
    }
}

private fun TandemMobileSession.offerPlanningUndo(
    budgetId: String,
    mark: String,
    message: UiText,
    redo: Boolean,
) {
    val label = uiText(if (redo) Res.string.session_redo else Res.string.session_undo)
    transactions.showUndoNotice(message, budgetId, label) { revertPlanning(budgetId, mark, redoing = redo) }
}

/** Takes back this device's planning changes after [mark], then offers to take that back in turn. */
private suspend fun TandemMobileSession.revertPlanning(
    budgetId: String,
    mark: String,
    redoing: Boolean,
) {
    val store = planning.writableStore(budgetId) ?: return
    val result =
        expectedResult { store.changeMark() to store.undoSince(mark) }.getOrNull()
    when {
        result == null -> {
            transactions.showNotice(uiText(Res.string.session_undo_change_failed), budgetId, InlineMessageKind.ERROR)
        }

        result.second.reverted == 0 -> {
            transactions.showNotice(uiText(Res.string.sync_history_undo_nothing), budgetId, InlineMessageKind.WARNING)
        }

        else -> {
            val done = uiText(if (redoing) Res.string.planning_change_redone else Res.string.planning_change_undone)
            offerPlanningUndo(budgetId, result.first, done, redo = !redoing)
        }
    }
}
