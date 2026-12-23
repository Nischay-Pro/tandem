package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.queued.QueuedEditKind
import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.categoryGroupIdOverridesFor
import app.tandemforactual.ui.core.session.resolveCategoryGroupId
import app.tandemforactual.ui.core.session.resolveCategoryId
import kotlinx.serialization.json.JsonObject

/**
 * [budgetId]'s edits waiting to sync as the shared model reads them, each category in its group from [categoryRecords]
 * and each id made on this device read as the server id the queue's aliases give it, as the budget screen reads them.
 */
internal fun BudgetReorderQueueState.waitingEditsFor(
    budgetId: String,
    categoryRecords: List<BudgetRecordEntity>,
): WaitingEdits {
    val edits = moves.filter { it.budgetId == budgetId }.map { resolvedDelete(budgetId, it) }.queuedEdits()
    if (edits.isEmpty()) return WaitingEdits()
    val grouped = edits.any { it.kind == QueuedEditKind.DELETE_CATEGORY_GROUP }
    return WaitingEdits(edits, if (grouped) categoryGroupIds(categoryRecords, categoryGroupIdOverridesFor(budgetId)) else emptyMap())
}

/**
 * The months among [records] still in the budget that [wanted] picks, by id, oldest first, as they read once the edits
 * sync. With nothing waiting only the wanted months are read; otherwise the walk reads them all, as the budget screen does.
 */
internal fun WaitingEdits.recordMonths(
    records: List<BudgetRecordEntity>,
    wanted: (String) -> Boolean = { true },
): List<Pair<String, JsonObject>> {
    val walked = edits.isNotEmpty() || !activity.isEmpty()
    val kept = records.filter { !it.localDeleted && !it.remoteDeleted && (walked || wanted(it.recordId)) }
    return months(kept.mapNotNull { record -> record.recordBody()?.let { record.recordId to it } }).filter { wanted(it.first) }
}

private fun BudgetReorderQueueState.resolvedDelete(
    budgetId: String,
    move: QueuedBudgetReorder,
): QueuedBudgetReorder {
    val itemId =
        when (move.kind) {
            BudgetReorderKind.DELETE_CATEGORY, BudgetReorderKind.RESTORE_CATEGORY -> resolveCategoryId(budgetId, move.itemId)
            BudgetReorderKind.DELETE_CATEGORY_GROUP -> resolveCategoryGroupId(budgetId, move.itemId)
            else -> return move
        }
    return move.copy(itemId = itemId, targetId = move.targetId?.let { resolveCategoryId(budgetId, it) })
}
