package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD

/** What exists only inside the group that [create] adds, itself first: its new categories and every edit that touches nothing else. */
internal fun BudgetReorderQueueState.insideNewGroup(create: QueuedBudgetReorder): List<QueuedBudgetReorder> {
    val newIds = mutableSetOf(create.itemId)
    val inside =
        moves.filter { move ->
            val taken = move != create && move.budgetId == create.budgetId && move.staysInside(newIds)
            if (taken && move.kind == BudgetReorderKind.CREATE_CATEGORY) newIds += move.itemId
            taken
        }
    return listOf(create) + inside
}

private fun QueuedBudgetReorder.staysInside(newIds: Set<String>): Boolean =
    when {
        kind == BudgetReorderKind.CREATE_CATEGORY -> parentGroupId in newIds
        kind == BudgetReorderKind.MOVE_BUDGET_MONEY -> movesMoneyInside(newIds)
        baseOrder.isNotEmpty() -> reordersOnly(newIds)
        else -> itemId in newIds && listOfNotNull(targetId, parentGroupId).all { it in newIds }
    }

private fun QueuedBudgetReorder.movesMoneyInside(newIds: Set<String>): Boolean {
    val payload = requirePayload()
    val sides = listOf(FROM_CATEGORY_ID_FIELD, TO_CATEGORY_ID_FIELD).map(payload::requiredString)
    return sides.any { it in newIds } && sides.all { it in newIds || it == TO_BUDGET_ID }
}

/** Whether a reorder only places [newIds], leaving everything else in the order it had. */
private fun QueuedBudgetReorder.reordersOnly(newIds: Set<String>): Boolean =
    desiredOrder.any { it in newIds } && desiredOrder.filterNot { it in newIds } == baseOrder.filterNot { it in newIds }

/** Takes [dropped] changes that were never sent out of the queue, with each item showing what's still queued for it. */
internal fun BudgetReorderQueueState.withoutUnsent(dropped: List<QueuedBudgetReorder>): BudgetReorderQueueState {
    val remainingMoves = moves - dropped.toSet()
    val withdrawn = failedStatuses(dropped, remainingMoves, null).mapValues { (_, status) -> status.copy(warning = false) }
    return copy(moves = remainingMoves, statuses = statuses + withdrawn).withOverridesReplayed(dropped, remainingMoves)
}

/** The queue without [budgetId]'s changes, once the budget is gone. One of them waiting first no longer holds up the rest. */
internal fun BudgetReorderQueueState.withoutBudget(budgetId: String): BudgetReorderQueueState =
    withoutUnsent(moves.filter { it.budgetId == budgetId })
        .copy(waitingForConnection = waitingForConnection && moves.firstOrNull()?.budgetId != budgetId)
