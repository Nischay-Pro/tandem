package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.CategoryBudgetMove
import app.tandemforactual.data.counting.PendingCategoryDeletes
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.countingSources
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.categoryGroupIdOverridesFor
import app.tandemforactual.ui.core.session.resolveCategoryGroupId
import app.tandemforactual.ui.core.session.resolveCategoryId
import app.tandemforactual.ui.core.session.withoutUndoneDeletes

/**
 * The queued [moves]' deletes as counting and reports read them once they sync. [groupOf] is each category's group and
 * [incomeIds] the income categories: like Actual, a deleted expense category's budget goes to its transfer category, an
 * income category's goes nowhere, and a group delete moves the budget of every category the group still holds.
 */
internal fun pendingCategoryDeletes(
    moves: List<QueuedBudgetReorder>,
    groupOf: Map<String, String>,
    incomeIds: Set<String>,
): PendingCategoryDeletes {
    val deletes = moves.withoutUndoneDeletes().filter { it.kind in budgetDeleteKinds }
    if (deletes.isEmpty()) return PendingCategoryDeletes()
    val homes = groupOf.toMutableMap()
    val categoryIds = mutableSetOf<String>()
    val budgetMoves = mutableListOf<CategoryBudgetMove>()
    deletes.forEach { delete ->
        val group = delete.kind == BudgetReorderKind.DELETE_CATEGORY_GROUP
        val sources = if (group) homes.filterValues { it == delete.itemId }.keys else setOf(delete.itemId)
        val budgeted = if (group) sources else sources - incomeIds
        delete.targetId?.let { budgetMoves += CategoryBudgetMove(budgeted, it) }
        categoryIds += sources
        homes.keys.removeAll(sources)
    }
    val groupIds = deletes.filter { it.kind == BudgetReorderKind.DELETE_CATEGORY_GROUP }.mapTo(HashSet()) { it.itemId }
    return PendingCategoryDeletes(pendingCategoryTransfers(moves, groupOf), categoryIds, groupIds, budgetMoves)
}

/**
 * [budgetId]'s queued deletes as [pendingCategoryDeletes] reads them, each category in its group from [categoryRecords]
 * and each id made on this device read as the server id the queue's aliases give it, as the budget screen reads them.
 * A category is income by its own flag, whatever its group, as Actual's deleteCategory checks.
 */
internal fun BudgetReorderQueueState.pendingCategoryDeletesFor(
    budgetId: String,
    categoryRecords: List<BudgetRecordEntity>,
): PendingCategoryDeletes {
    val queued = moves.filter { it.budgetId == budgetId }
    if (queued.none { it.kind in budgetDeleteKinds }) return PendingCategoryDeletes()
    val sources = countingSources(categoryRecords, emptyList(), emptyList(), emptyList())
    val categories = countingBook(sources, emptyMap(), emptyMap()).categories
    val incomeIds = categories.values.filter { it.income }.mapTo(HashSet()) { it.id }
    val resolved = queued.map { resolvedDelete(budgetId, it) }
    return pendingCategoryDeletes(resolved, categoryGroupIds(categoryRecords, categoryGroupIdOverridesFor(budgetId)), incomeIds)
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
