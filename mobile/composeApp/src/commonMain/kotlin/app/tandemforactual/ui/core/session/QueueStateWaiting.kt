package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.UiText

internal fun BudgetReorderQueueState.waitForConnection(
    move: QueuedBudgetReorder,
    message: UiText,
): BudgetReorderQueueState {
    if (moves.firstOrNull() != move) return this
    return copy(
        waitingForConnection = true,
        statuses =
            statuses +
                statusKeysFor(move).associateWith { key ->
                    (statuses[key] ?: BudgetReorderStatus()).copy(message = message, warning = true)
                },
    )
}

internal fun BudgetReorderQueueState.holdForReview(
    move: QueuedBudgetReorder,
    message: UiText,
): BudgetReorderQueueState {
    if (moves.firstOrNull() != move) return this
    return copy(
        waitingForConnection = true,
        statuses =
            statuses +
                statusKeysFor(move).associateWith { key ->
                    (statuses[key] ?: BudgetReorderStatus()).copy(message = message, warning = true)
                },
    )
}

internal fun BudgetReorderQueueState.resumeAfterConnection(): BudgetReorderQueueState {
    val queuedKeys = moves.map { budgetReorderStatusKey(it.budgetId, it.scopeId) }.distinct()
    return copy(
        waitingForConnection = false,
        statuses =
            statuses +
                queuedKeys.associateWith { key ->
                    (statuses[key] ?: BudgetReorderStatus()).copy(message = null, warning = false)
                },
    )
}

internal fun BudgetReorderQueueState.clearMessage(
    budgetId: String,
    scopeId: String,
): BudgetReorderQueueState {
    if (waitingForConnection) return this
    val key = budgetReorderStatusKey(budgetId, scopeId)
    val current = statusFor(budgetId, scopeId)
    return copy(statuses = statuses + (key to current.copy(message = null, warning = false)))
}
