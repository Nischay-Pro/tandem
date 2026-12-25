package app.tandemforactual.ui.core.session

/** Points edits made since [previous] at the real ids of records whose creation has finished, so none is sent with a temporary id. */
internal fun BudgetReorderQueueState.withCreatedIds(
    created: Map<String, String>,
    previous: List<QueuedBudgetReorder>,
): BudgetReorderQueueState {
    if (created.isEmpty()) return this
    val known = previous.toSet()
    return copy(
        moves =
            moves.map { move ->
                if (move in known) {
                    move
                } else {
                    created.entries.fold(move) { current, (localId, actualId) -> current.replaceItemId(move.budgetId, localId, actualId) }
                }
            },
    )
}
