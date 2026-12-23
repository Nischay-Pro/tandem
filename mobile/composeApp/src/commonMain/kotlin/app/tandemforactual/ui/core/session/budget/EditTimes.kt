package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.ui.core.session.BudgetReorderQueueState

/** Dates the edits [before] didn't have yet, so a later save never makes an edit look newer than it is. */
internal fun BudgetReorderQueueState.withEditTimes(
    before: BudgetReorderQueueState,
    nowEpochMillis: Long,
): BudgetReorderQueueState {
    val known = before.moves.mapTo(mutableSetOf()) { it.operationId }
    return copy(
        moves =
            moves.map { move ->
                if (move.editedAtEpochMs == null && move.operationId !in known) move.copy(editedAtEpochMs = nowEpochMillis) else move
            },
    )
}
