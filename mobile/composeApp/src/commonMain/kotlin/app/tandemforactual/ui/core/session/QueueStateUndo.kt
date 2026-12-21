package app.tandemforactual.ui.core.session

private val categoryDeleteKinds = setOf(BudgetReorderKind.DELETE_CATEGORY, BudgetReorderKind.RESTORE_CATEGORY)

/**
 * The queued changes as they'll stand once they all sync: a category restore queued behind that category's delete takes
 * the delete back, budget transfer and all, so neither changes anything.
 */
internal fun List<QueuedBudgetReorder>.withoutUndoneDeletes(): List<QueuedBudgetReorder> {
    val undone = mutableSetOf<String>()
    forEachIndexed { index, restore ->
        if (restore.kind != BudgetReorderKind.RESTORE_CATEGORY) return@forEachIndexed
        val delete = take(index).lastOrNull { it.deletes(restore) && it.operationId !in undone } ?: return@forEachIndexed
        undone += delete.operationId
        undone += restore.operationId
    }
    return filterNot { it.operationId in undone }
}

private fun QueuedBudgetReorder.deletes(restore: QueuedBudgetReorder): Boolean =
    kind == BudgetReorderKind.DELETE_CATEGORY && sameCategoryAs(restore)

private fun QueuedBudgetReorder.sameCategoryAs(other: QueuedBudgetReorder): Boolean = budgetId == other.budgetId && itemId == other.itemId

/** [deletedCategoryIds] once [failedMoves] leave the queue: a category stays deleted only while its last queued change deletes it. */
internal fun BudgetReorderQueueState.deletedCategoryIdsWithout(
    failedMoves: List<QueuedBudgetReorder>,
    remainingMoves: List<QueuedBudgetReorder>,
): Set<String> {
    val failed = failedMoves.filter { it.kind in categoryDeleteKinds }
    val stillDeleted =
        failed.filter { move ->
            val last = remainingMoves.lastOrNull { it.kind in categoryDeleteKinds && it.sameCategoryAs(move) }
            last?.kind == BudgetReorderKind.DELETE_CATEGORY
        }
    return deletedCategoryIds - failed.map(::deleteKey).toSet() + stillDeleted.map(::deleteKey)
}

private fun deleteKey(move: QueuedBudgetReorder) = categoryVisibilityKey(move.budgetId, move.itemId)
