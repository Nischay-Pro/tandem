package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.planning.UndoneChange
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.undoneChanges
import app.tandemforactual.ui.core.session.expectedResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** What was undone in Tandem, on this device or, with extension sync, on another. */
internal fun PlanningController.undoneChanges(budgetId: String): Flow<List<UndoneChange>> =
    planningStore(budgetId)?.undoneChanges() ?: flowOf(emptyList())

/** Remembers that [result] took back the change [changeId], unless it changed nothing. */
internal suspend fun PlanningController.noteUndone(
    budgetId: String,
    changeId: String,
    extension: Boolean,
    result: UndoResult,
) {
    val (after, upTo) = result.wrote ?: return
    if (result.reverted == 0) return
    val partly = result.skipped + result.missing + result.unknown + result.kept > 0
    val store = writableStore(budgetId) ?: return
    expectedResult { store.save(UndoneChange(changeId, after, upTo, partly, extension)) }
}
