package app.tandemforactual.ui.core.session

import kotlin.uuid.Uuid

/**
 * Takes the head out of the queue when its stored write is already done or discarded. A finished category or group create
 * stays as a refresh, so the edits behind it still get the id Actual gave it.
 */
internal fun BudgetReorderQueueState.settleFinishedHead(move: QueuedBudgetReorder): BudgetReorderQueueState {
    if (moves.firstOrNull() != move) return this
    if (move.kind !in refreshedAfterFinishedCreate) return complete(move, refreshFailed = false, message = null)
    return copy(moves = moves.map { if (it == move) it.copy(operationId = Uuid.random().toString(), refreshOnly = true) else it })
}

private val refreshedAfterFinishedCreate = setOf(BudgetReorderKind.CREATE_CATEGORY, BudgetReorderKind.CREATE_CATEGORY_GROUP)
