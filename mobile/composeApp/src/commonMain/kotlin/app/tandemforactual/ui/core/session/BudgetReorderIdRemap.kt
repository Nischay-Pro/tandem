package app.tandemforactual.ui.core.session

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

internal fun QueuedBudgetReorder.replaceCategoryId(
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
