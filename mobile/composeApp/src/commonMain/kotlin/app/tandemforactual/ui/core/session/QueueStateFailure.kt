package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.UiText

internal fun BudgetReorderQueueState.discardOperation(operationId: String): BudgetReorderQueueState {
    val move = moves.firstOrNull { it.operationId == operationId } ?: return this
    val discarded = failHead(move, null).copy(waitingForConnection = false)
    return discarded.copy(
        statuses =
            discarded.statuses.mapValues { (_, status) ->
                if (status.message == null) status.copy(message = null, warning = false) else status
            },
    )
}

/** Takes a change that was never sent out of the queue, wherever it is, as if it had never been made. */
internal fun BudgetReorderQueueState.withdraw(move: QueuedBudgetReorder): BudgetReorderQueueState {
    if (move !in moves) return this
    val remainingMoves = moves - move
    val withdrawn = failedStatuses(listOf(move), remainingMoves, null).mapValues { (_, status) -> status.copy(warning = false) }
    return copy(moves = remainingMoves, statuses = statuses + withdrawn).clearFailedCategoryOverrides(listOf(move), remainingMoves)
}

/**
 * Fails the change at the head of the queue. When it's stored as rejected, Actual never applied it, so an undo queued
 * behind a rejected category delete goes too.
 */
internal fun BudgetReorderQueueState.failHeadAfterSend(
    move: QueuedBudgetReorder,
    message: UiText?,
    storedRejected: Boolean,
): BudgetReorderQueueState = (if (storedRejected) withoutUndoOf(move) else this).failHead(move, message)

/** Drops the undo queued behind a category delete that Actual rejected: with nothing deleted, there's nothing to undo. */
internal fun BudgetReorderQueueState.withoutUndoOf(delete: QueuedBudgetReorder): BudgetReorderQueueState {
    if (delete.kind != BudgetReorderKind.DELETE_CATEGORY) return this
    return moves
        .filter { it.kind == BudgetReorderKind.RESTORE_CATEGORY && it.budgetId == delete.budgetId && it.itemId == delete.itemId }
        .fold(this) { queue, restore -> queue.withdraw(restore) }
}

internal fun BudgetReorderQueueState.clearCompletedVisibilityOverrides(budgetId: String): BudgetReorderQueueState {
    val pendingCategoryIds =
        moves
            .filter { it.budgetId == budgetId && it.kind in setOf(BudgetReorderKind.HIDE_CATEGORY, BudgetReorderKind.SHOW_CATEGORY) }
            .map { it.itemId }
            .toSet()
    val prefix = "$budgetId::"
    return copy(
        categoryVisibilityOverrides =
            categoryVisibilityOverrides.filter { (key, _) ->
                !key.startsWith(prefix) || key.removePrefix(prefix) in pendingCategoryIds
            },
        statuses =
            statuses.mapValues { (key, status) ->
                if (key.startsWith(prefix) && status.pendingCount == 0) {
                    status.copy(message = null, warning = false, optimisticOrder = null)
                } else {
                    status
                }
            },
    )
}

internal fun BudgetReorderQueueState.failAll(message: UiText): BudgetReorderQueueState {
    val failedKeys = moves.map { budgetReorderStatusKey(it.budgetId, it.scopeId) }.distinct()
    val failedVisibilityKeys =
        moves
            .filter { it.kind in setOf(BudgetReorderKind.HIDE_CATEGORY, BudgetReorderKind.SHOW_CATEGORY) }
            .map { categoryVisibilityKey(it.budgetId, it.itemId) }
    val failedGroupNameKeys =
        moves
            .filter { it.kind in setOf(BudgetReorderKind.RENAME_CATEGORY_GROUP, BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME) }
            .map { categoryVisibilityKey(it.budgetId, it.itemId) }
    return copy(
        moves = emptyList(),
        waitingForConnection = false,
        categoryVisibilityOverrides = categoryVisibilityOverrides - failedVisibilityKeys,
        categoryGroupNameOverrides = categoryGroupNameOverrides - failedGroupNameKeys,
        statuses =
            statuses +
                failedKeys.associateWith { key ->
                    (statuses[key] ?: BudgetReorderStatus()).copy(
                        pendingCount = 0,
                        message = message,
                        warning = false,
                        optimisticOrder = null,
                    )
                },
    )
}

internal fun BudgetReorderQueueState.failHead(
    move: QueuedBudgetReorder,
    message: UiText?,
): BudgetReorderQueueState {
    if (moves.firstOrNull() != move) return this
    if (move.kind == BudgetReorderKind.SET_ORDER) {
        val remainingMoves = moves.drop(1)
        return copy(
            moves = remainingMoves,
            statuses = statuses + settleOrderBatch(move, remainingMoves, message, keepOptimisticOrder = false),
            waitingForConnection = false,
        )
    }
    val failedMoves = failedMovesFor(move)
    val failedSet = failedMoves.toSet()
    val remainingMoves = moves.filterNot { it in failedSet }
    val nextStatuses = failedStatuses(failedMoves, remainingMoves, message)
    return copy(
        moves = remainingMoves,
        statuses = statuses + nextStatuses,
        waitingForConnection = false,
    ).clearFailedCategoryOverrides(failedMoves, remainingMoves)
        .clearFailedGroupOverrides(failedMoves, remainingMoves)
}

private fun BudgetReorderQueueState.failedMovesFor(move: QueuedBudgetReorder): List<QueuedBudgetReorder> =
    if (move.kind == BudgetReorderKind.CREATE_CATEGORY_GROUP) {
        moves.filter { queued ->
            val related =
                queued.itemId == move.itemId ||
                    queued.targetId == move.itemId ||
                    queued.parentGroupId == move.itemId ||
                    move.itemId in queued.desiredOrder
            queued == move || (queued.budgetId == move.budgetId && related)
        }
    } else {
        listOf(move)
    }

private fun BudgetReorderQueueState.failedStatuses(
    failedMoves: List<QueuedBudgetReorder>,
    remainingMoves: List<QueuedBudgetReorder>,
    message: UiText?,
): Map<String, BudgetReorderStatus> {
    val affectedKeys = failedMoves.map { budgetReorderStatusKey(it.budgetId, it.scopeId) }.distinct()
    return affectedKeys.associateWith { key ->
        val removedCount = failedMoves.count { budgetReorderStatusKey(it.budgetId, it.scopeId) == key }
        val remaining = remainingMoves.filter { budgetReorderStatusKey(it.budgetId, it.scopeId) == key }
        val latestOrder = remaining.lastOrNull { it.kind in budgetOrderKinds }?.desiredOrder
        val current = statuses[key] ?: BudgetReorderStatus()
        if (remaining.isEmpty()) {
            BudgetReorderStatus(message = message, warning = true)
        } else {
            current.copy(
                pendingCount = (current.pendingCount - removedCount).coerceAtLeast(0),
                message = message,
                warning = true,
                optimisticOrder = latestOrder ?: current.optimisticOrder,
            )
        }
    }
}

private fun BudgetReorderQueueState.clearFailedCategoryOverrides(
    failedMoves: List<QueuedBudgetReorder>,
    remainingMoves: List<QueuedBudgetReorder>,
): BudgetReorderQueueState {
    val visibilityKeys =
        failedMoves
            .filter { it.kind in setOf(BudgetReorderKind.HIDE_CATEGORY, BudgetReorderKind.SHOW_CATEGORY) }
            .map { categoryVisibilityKey(it.budgetId, it.itemId) }
            .filterNot { key ->
                remainingMoves.any {
                    categoryVisibilityKey(it.budgetId, it.itemId) == key &&
                        it.kind in setOf(BudgetReorderKind.HIDE_CATEGORY, BudgetReorderKind.SHOW_CATEGORY)
                }
            }
    val categoryNameKeys =
        failedMoves
            .filter { it.kind in setOf(BudgetReorderKind.RENAME_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_RENAME) }
            .map { categoryVisibilityKey(it.budgetId, it.itemId) }
            .filterNot { key ->
                remainingMoves.any {
                    categoryVisibilityKey(it.budgetId, it.itemId) == key &&
                        it.kind in setOf(BudgetReorderKind.RENAME_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_RENAME)
                }
            }
    val categoryMoveKeys =
        failedMoves
            .filter { it.kind == BudgetReorderKind.MOVE_CATEGORY_TO_GROUP }
            .map { categoryVisibilityKey(it.budgetId, it.itemId) }
            .filterNot { key ->
                remainingMoves.any {
                    categoryVisibilityKey(it.budgetId, it.itemId) == key &&
                        it.kind == BudgetReorderKind.MOVE_CATEGORY_TO_GROUP
                }
            }
    val deletedCategoryKeys =
        failedMoves
            .filter { it.kind == BudgetReorderKind.DELETE_CATEGORY }
            .map { categoryVisibilityKey(it.budgetId, it.itemId) }
            .filterNot { key ->
                remainingMoves.any {
                    categoryVisibilityKey(it.budgetId, it.itemId) == key &&
                        it.kind == BudgetReorderKind.DELETE_CATEGORY
                }
            }
    return copy(
        categoryVisibilityOverrides = categoryVisibilityOverrides - visibilityKeys,
        categoryNameOverrides = categoryNameOverrides - categoryNameKeys,
        categoryGroupIdOverrides = categoryGroupIdOverrides - categoryMoveKeys,
        deletedCategoryIds = deletedCategoryIds - deletedCategoryKeys,
    )
}

private fun BudgetReorderQueueState.clearFailedGroupOverrides(
    failedMoves: List<QueuedBudgetReorder>,
    remainingMoves: List<QueuedBudgetReorder>,
): BudgetReorderQueueState {
    val groupNameKeys =
        failedMoves
            .filter { it.kind in setOf(BudgetReorderKind.RENAME_CATEGORY_GROUP, BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME) }
            .map { categoryVisibilityKey(it.budgetId, it.itemId) }
            .filterNot { key ->
                remainingMoves.any {
                    categoryVisibilityKey(it.budgetId, it.itemId) == key &&
                        it.kind in setOf(BudgetReorderKind.RENAME_CATEGORY_GROUP, BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME)
                }
            }
    val groupVisibilityKeys =
        failedMoves
            .filter { it.kind in setOf(BudgetReorderKind.HIDE_CATEGORY_GROUP, BudgetReorderKind.SHOW_CATEGORY_GROUP) }
            .map { categoryVisibilityKey(it.budgetId, it.itemId) }
            .filterNot { key ->
                remainingMoves.any {
                    categoryVisibilityKey(it.budgetId, it.itemId) == key &&
                        it.kind in setOf(BudgetReorderKind.HIDE_CATEGORY_GROUP, BudgetReorderKind.SHOW_CATEGORY_GROUP)
                }
            }
    return copy(
        categoryGroupNameOverrides = categoryGroupNameOverrides - groupNameKeys,
        categoryGroupVisibilityOverrides = categoryGroupVisibilityOverrides - groupVisibilityKeys,
    )
}
