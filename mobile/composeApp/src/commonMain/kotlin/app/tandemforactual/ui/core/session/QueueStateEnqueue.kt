package app.tandemforactual.ui.core.session

internal fun BudgetReorderQueueState.enqueue(move: QueuedBudgetReorder): BudgetReorderQueueState {
    val key = budgetReorderStatusKey(move.budgetId, move.scopeId)
    val current = statusFor(move.budgetId, move.scopeId)
    val hiddenOverride = categoryHiddenOverride(move)
    val groupHiddenOverride = categoryGroupHiddenOverride(move)
    val groupNameOverride = categoryGroupNameOverride(move)
    val categoryNameOverride =
        move.name?.takeIf { move.kind in setOf(BudgetReorderKind.RENAME_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_RENAME) }
    val hasOrderingChange = hasOrderingChange(move)
    return copy(
        moves = moves + move.copy(requiresEncryptionPassword = move.requiresEncryptionPassword || move.encryptionPassword != null),
        statuses =
            statuses +
                (
                    key to
                        current.copy(
                            pendingCount = current.pendingCount + 1,
                            message = current.message.takeIf { waitingForConnection },
                            warning = current.warning && waitingForConnection,
                            optimisticOrder = move.desiredOrder.takeIf { hasOrderingChange } ?: current.optimisticOrder,
                        )
                ),
        categoryVisibilityOverrides =
            if (hiddenOverride == null) {
                categoryVisibilityOverrides
            } else {
                categoryVisibilityOverrides + (categoryVisibilityKey(move.budgetId, move.itemId) to hiddenOverride)
            },
        categoryGroupNameOverrides =
            if (groupNameOverride == null) {
                categoryGroupNameOverrides
            } else {
                categoryGroupNameOverrides + (categoryVisibilityKey(move.budgetId, move.itemId) to groupNameOverride)
            },
        categoryNameOverrides =
            if (categoryNameOverride == null) {
                categoryNameOverrides
            } else {
                categoryNameOverrides + (categoryVisibilityKey(move.budgetId, move.itemId) to categoryNameOverride)
            },
        categoryGroupIdOverrides =
            if (move.kind == BudgetReorderKind.MOVE_CATEGORY_TO_GROUP && move.parentGroupId != null) {
                categoryGroupIdOverrides + (categoryVisibilityKey(move.budgetId, move.itemId) to move.parentGroupId)
            } else {
                categoryGroupIdOverrides
            },
        categoryGroupVisibilityOverrides =
            if (groupHiddenOverride == null) {
                categoryGroupVisibilityOverrides
            } else {
                categoryGroupVisibilityOverrides + (categoryVisibilityKey(move.budgetId, move.itemId) to groupHiddenOverride)
            },
        deletedCategoryIds =
            when (move.kind) {
                BudgetReorderKind.DELETE_CATEGORY -> deletedCategoryIds + categoryVisibilityKey(move.budgetId, move.itemId)
                BudgetReorderKind.RESTORE_CATEGORY -> deletedCategoryIds - categoryVisibilityKey(move.budgetId, move.itemId)
                else -> deletedCategoryIds
            },
    )
}

private fun categoryHiddenOverride(move: QueuedBudgetReorder): Boolean? =
    when (move.kind) {
        BudgetReorderKind.HIDE_CATEGORY -> true
        BudgetReorderKind.SHOW_CATEGORY -> false
        else -> null
    }

private fun categoryGroupHiddenOverride(move: QueuedBudgetReorder): Boolean? =
    when (move.kind) {
        BudgetReorderKind.HIDE_CATEGORY_GROUP -> true
        BudgetReorderKind.SHOW_CATEGORY_GROUP -> false
        else -> null
    }

private fun categoryGroupNameOverride(move: QueuedBudgetReorder): String? =
    move.name?.takeIf {
        move.kind in
            setOf(
                BudgetReorderKind.RENAME_CATEGORY_GROUP,
                BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
            )
    }

private fun hasOrderingChange(move: QueuedBudgetReorder): Boolean =
    move.kind in
        setOf(
            BudgetReorderKind.CATEGORY,
            BudgetReorderKind.CATEGORY_GROUP,
            BudgetReorderKind.HIDE_CATEGORY,
            BudgetReorderKind.SHOW_CATEGORY,
            BudgetReorderKind.CREATE_CATEGORY_GROUP,
            BudgetReorderKind.CREATE_CATEGORY,
            BudgetReorderKind.MOVE_ACCOUNT,
        )

internal fun QueuedBudgetReorder.isWaitingForPassword(): Boolean = requiresEncryptionPassword && encryptionPassword.isNullOrBlank()

/**
 * When the head budget is locked or [isReplaced] on the server, puts the first other budget whose next edit can be sent
 * ahead of it, keeping each budget's own order; null when no other budget can go first.
 */
internal fun BudgetReorderQueueState.withSendableBudgetFirst(isReplaced: (String) -> Boolean = { false }): BudgetReorderQueueState? {
    val stuck = { move: QueuedBudgetReorder -> move.isWaitingForPassword() || isReplaced(move.budgetId) }
    val next = (moves - heldMoves()).distinctBy { it.budgetId }.firstOrNull { !stuck(it) }
    if (next == null || !stuck(moves.first())) return null
    val (readyMoves, otherMoves) = moves.partition { it.budgetId == next.budgetId }
    return copy(moves = readyMoves + otherMoves)
}

internal fun BudgetReorderQueueState.enqueueIfMissing(move: QueuedBudgetReorder): BudgetReorderQueueState =
    if (moves.any { it.operationId == move.operationId }) this else enqueue(move)
