package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ENABLED_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NOTE_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.session.requiredAssignments
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

internal fun BudgetEditQueue.pendingCategoryBudgetOverrides(
    budgetId: String,
    month: String,
): Map<String, Long> {
    val overrides = mutableMapOf<String, Long>()
    budgetReorderQueue.moves.filter { it.budgetId == budgetId }.forEach { move ->
        val payload = move.payloadJson?.let(::parseQueuePayload) ?: return@forEach
        if (payload.stringValue(MONTH_FIELD) != month) return@forEach
        when (move.kind) {
            BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
                payload.longValue(AMOUNT_MINOR_FIELD)?.let { overrides[move.itemId] = it }
            }

            BudgetReorderKind.APPLY_BUDGET_TEMPLATE, BudgetReorderKind.APPLY_GOAL_TEMPLATES, BudgetReorderKind.MOVE_BUDGET_MONEY -> {
                payload.requiredAssignments().forEach { (categoryId, amountMinor) -> overrides[categoryId] = amountMinor }
            }

            else -> {}
        }
    }
    return overrides
}

/** Each category's rollover in [month] once the queued changes sync: as in Actual, a change applies from its month on. */
internal fun BudgetEditQueue.pendingCategoryCarryoverOverrides(
    budgetId: String,
    month: String,
): Map<String, Boolean> =
    budgetReorderQueue.moves
        .filter { move ->
            val editMonth = move.payloadJson?.let(::parseQueuePayload)?.stringValue(MONTH_FIELD) ?: return@filter false
            move.budgetId == budgetId && move.kind == BudgetReorderKind.SET_CATEGORY_CARRYOVER && editMonth <= month
        }.associate {
            it.itemId to (
                it.payloadJson
                    ?.let(::parseQueuePayload)
                    ?.get(ENABLED_FIELD)
                    ?.jsonPrimitive
                    ?.booleanOrNull ?: false
            )
        }

/** Notes of one [kind] still waiting to sync, by item id; the latest queued edit wins. */
internal fun BudgetEditQueue.noteOverridesFor(
    budgetId: String,
    kind: BudgetReorderKind,
): Map<String, String> =
    budgetReorderQueue.moves
        .filter { it.budgetId == budgetId && it.kind == kind }
        .associate { move ->
            val payload = move.payloadJson?.let(::parseQueuePayload)
            move.itemId to payload?.stringValue(NOTE_FIELD).orEmpty()
        }
