package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.session.requiredAssignments
import app.tandemforactual.ui.core.session.resolveCategoryId
import app.tandemforactual.ui.core.session.withoutUndoneDeletes
import app.tandemforactual.ui.core.state.budgetDeleteKinds
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonObject

/**
 * Whether the queued edits leave any of [categoryIds] a budget in some month, or delete another category into one of them,
 * with or without the changes held for review: Actual may or may not have those.
 */
internal fun BudgetEditQueue.hasWaitingBudget(
    budgetId: String,
    categoryIds: Set<String>,
): Boolean {
    val ids = categoryIds.map { budgetReorderQueue.resolveCategoryId(budgetId, it) }
    val moves = pendingBudgetMutationsFor(budgetId).withoutUndoneDeletes()
    return moves.any { it.kind in budgetDeleteKinds && it.targetId in ids } ||
        listOf(moves, countedMutationsFor(budgetId).withoutUndoneDeletes()).any { edits ->
            waitingBudgets(edits).any { (key, amount) -> key.second in ids && amount != 0L }
        }
}

/** Each month and category's budget after [moves], counted from nothing. */
private fun waitingBudgets(moves: List<QueuedBudgetReorder>): Map<Pair<String, String>, Long> {
    val budgets = mutableMapOf<Pair<String, String>, Long>()
    moves.forEach { move ->
        val payload = parseQueuePayload(move.payloadJson) ?: return@forEach
        val month = payload.stringValue(MONTH_FIELD) ?: return@forEach
        when (move.kind) {
            BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
                payload.longValue(AMOUNT_MINOR_FIELD)?.let { budgets[month to move.itemId] = it }
            }

            BudgetReorderKind.APPLY_BUDGET_TEMPLATE, BudgetReorderKind.APPLY_GOAL_TEMPLATES -> {
                payload.requiredAssignments().forEach { (id, amount) -> budgets[month to id] = amount }
            }

            BudgetReorderKind.MOVE_BUDGET_MONEY -> {
                budgets.moveMoney(month, payload)
            }

            else -> {}
        }
    }
    return budgets
}

/** Undoing a move puts back the amounts it lists; any other move takes from one category and gives to the other. */
private fun MutableMap<Pair<String, String>, Long>.moveMoney(
    month: String,
    payload: JsonObject,
) {
    val restored = payload.requiredAssignments()
    if (restored.isNotEmpty()) {
        restored.forEach { (id, amount) -> this[month to id] = amount }
        return
    }
    val amount = payload.longValue(AMOUNT_MINOR_FIELD) ?: return
    listOf(FROM_CATEGORY_ID_FIELD to -amount, TO_CATEGORY_ID_FIELD to amount).forEach { (field, change) ->
        payload.stringValue(field)?.let { this[month to it] = (this[month to it] ?: 0L) + change }
    }
}
