package app.tandemforactual.ui.core.session

/**
 * Points edits made since [previous] at the real ids of records whose creation has finished, so none is sent with a
 * temporary id and a pending name or visibility is kept under the real id.
 */
internal fun BudgetReorderQueueState.withCreatedIds(
    created: Map<String, String>,
    previous: List<QueuedBudgetReorder>,
): BudgetReorderQueueState {
    if (created.isEmpty()) return this
    val known = previous.toSet()
    val fresh = moves.filter { it !in known }
    var next =
        copy(
            moves =
                moves.map { move ->
                    if (move in known) {
                        move
                    } else {
                        created.entries.fold(move) { current, (localId, actualId) -> current.withRealId(localId, actualId) }
                    }
                },
        )
    for (budgetId in fresh.mapTo(mutableSetOf()) { it.budgetId }) {
        for ((localId, actualId) in created) {
            next = next.rekeyed(categoryVisibilityKey(budgetId, localId), categoryVisibilityKey(budgetId, actualId))
        }
    }
    return next
}

private fun QueuedBudgetReorder.withRealId(
    localId: String,
    actualId: String,
): QueuedBudgetReorder = replaceItemId(budgetId, localId, actualId).replaceGroupId(budgetId, localId, actualId)

private fun BudgetReorderQueueState.rekeyed(
    oldKey: String,
    newKey: String,
): BudgetReorderQueueState =
    copy(
        categoryNameOverrides = categoryNameOverrides.remapKey(oldKey, newKey),
        categoryGroupNameOverrides = categoryGroupNameOverrides.remapKey(oldKey, newKey),
        categoryGroupIdOverrides = categoryGroupIdOverrides.remapKey(oldKey, newKey),
        categoryVisibilityOverrides = categoryVisibilityOverrides.remapBooleanKey(oldKey, newKey),
        categoryGroupVisibilityOverrides = categoryGroupVisibilityOverrides.remapBooleanKey(oldKey, newKey),
    )
