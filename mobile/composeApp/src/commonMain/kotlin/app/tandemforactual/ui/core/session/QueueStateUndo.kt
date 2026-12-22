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
    return deletedCategoryIds - failed.map(::itemKey).toSet() + stillDeleted.map(::itemKey)
}

private fun itemKey(move: QueuedBudgetReorder) = categoryVisibilityKey(move.budgetId, move.itemId)

/** The restores queued behind [delete] before the category is deleted again, which undo it. */
internal fun BudgetReorderQueueState.undoOf(delete: QueuedBudgetReorder): List<QueuedBudgetReorder> {
    if (delete.kind != BudgetReorderKind.DELETE_CATEGORY) return emptyList()
    return moves
        .dropWhile { it != delete }
        .drop(1)
        .filter { it.sameCategoryAs(delete) }
        .takeWhile { it.kind != BudgetReorderKind.DELETE_CATEGORY }
        .filter { it.kind == BudgetReorderKind.RESTORE_CATEGORY }
}

/** What [withdraw] takes out of the queue with [move]: the changes that need it, such as edits to a group it creates, and its undo. */
internal fun BudgetReorderQueueState.withdrawnWith(move: QueuedBudgetReorder): List<QueuedBudgetReorder> =
    failedMovesFor(move) + undoOf(move)

/**
 * [discardOperation] for a change that never left this device: its undo goes too, even at the head of the queue, and a
 * new category group takes everything that exists only inside it.
 */
internal fun BudgetReorderQueueState.discardUnsentOperation(operationId: String): BudgetReorderQueueState {
    val move = moves.firstOrNull { it.operationId == operationId } ?: return this
    if (move.kind == BudgetReorderKind.CREATE_CATEGORY_GROUP) {
        return withoutUnsent(insideNewGroup(move)).copy(waitingForConnection = waitingForConnection && moves.first() != move)
    }
    return undoOf(move).fold(this) { queue, restore -> queue.withdraw(restore) }.discardOperation(operationId)
}

/** Overrides for the items of [dropped] as [remainingMoves] alone set them, so each shows its earlier queued value. */
internal fun BudgetReorderQueueState.withOverridesReplayed(
    dropped: List<QueuedBudgetReorder>,
    remainingMoves: List<QueuedBudgetReorder>,
): BudgetReorderQueueState {
    val keys = dropped.map(::itemKey).toSet()
    val replayed =
        remainingMoves
            .filter { itemKey(it) in keys }
            .fold(BudgetReorderQueueState()) { state, move -> state.enqueue(move) }
    return copy(
        categoryVisibilityOverrides = categoryVisibilityOverrides.replayed(keys, replayed.categoryVisibilityOverrides),
        categoryGroupNameOverrides = categoryGroupNameOverrides.replayed(keys, replayed.categoryGroupNameOverrides),
        categoryNameOverrides = categoryNameOverrides.replayed(keys, replayed.categoryNameOverrides),
        categoryGroupIdOverrides = categoryGroupIdOverrides.replayed(keys, replayed.categoryGroupIdOverrides),
        categoryGroupVisibilityOverrides = categoryGroupVisibilityOverrides.replayed(keys, replayed.categoryGroupVisibilityOverrides),
        deletedCategoryIds = deletedCategoryIds - keys + replayed.deletedCategoryIds,
    )
}

private fun <V> Map<String, V>.replayed(
    keys: Set<String>,
    replayed: Map<String, V>,
): Map<String, V> = this - keys + replayed
