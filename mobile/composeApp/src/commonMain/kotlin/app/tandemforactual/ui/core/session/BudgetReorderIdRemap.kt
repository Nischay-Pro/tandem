package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.UiText

internal fun QueuedBudgetReorder.replaceGroupId(
    budgetId: String,
    previousId: String,
    nextId: String,
): QueuedBudgetReorder =
    if (this.budgetId != budgetId) {
        this
    } else {
        copy(
            itemId = if (itemId == previousId) nextId else itemId,
            targetId = if (targetId == previousId) nextId else targetId,
            parentGroupId = if (parentGroupId == previousId) nextId else parentGroupId,
            desiredOrder = desiredOrder.map { if (it == previousId) nextId else it },
            baseOrder = baseOrder.map { if (it == previousId) nextId else it },
        )
    }

internal fun QueuedBudgetReorder.replaceItemId(
    budgetId: String,
    previousId: String,
    nextId: String,
): QueuedBudgetReorder =
    if (this.budgetId != budgetId) {
        this
    } else {
        copy(
            itemId = if (itemId == previousId) nextId else itemId,
            targetId = if (targetId == previousId) nextId else targetId,
            desiredOrder = desiredOrder.map { if (it == previousId) nextId else it },
            baseOrder = baseOrder.map { if (it == previousId) nextId else it },
            payloadJson = payloadJson?.replace("\"$previousId\"", "\"$nextId\""),
        )
    }

internal fun Map<String, String>.remapKey(
    oldKey: String,
    newKey: String,
): Map<String, String> = get(oldKey)?.let { value -> this - oldKey + (newKey to value) } ?: this

internal fun Map<String, Boolean>.remapBooleanKey(
    oldKey: String,
    newKey: String,
): Map<String, Boolean> = get(oldKey)?.let { value -> this - oldKey + (newKey to value) } ?: this

internal fun Set<String>.remapId(
    oldId: String,
    newId: String,
): Set<String> = if (oldId in this) (this - oldId) + newId else this

internal fun BudgetReorderQueueState.completePayeeCreate(
    move: QueuedBudgetReorder,
    serverPayeeId: String,
    refreshFailed: Boolean,
    message: UiText?,
): BudgetReorderQueueState {
    val completed = complete(move, refreshFailed, message)
    if (completed == this) return this
    return completed.copy(moves = completed.moves.map { it.replaceItemId(move.budgetId, move.itemId, serverPayeeId) })
}
