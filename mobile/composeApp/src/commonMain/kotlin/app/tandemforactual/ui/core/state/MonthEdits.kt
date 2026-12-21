package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.ENABLED_FIELD
import app.tandemforactual.ui.core.FOR_NEXT_MONTH_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.session.requiredAssignments
import app.tandemforactual.ui.core.session.undoneMove
import kotlinx.serialization.json.JsonObject

/**
 * A month's budgets and rollovers once the queued edits sync. [own] is each category's budget without the queued deletes,
 * [merged] with them moving budgets into their transfer categories in queue order, and [carryovers] each category's
 * rollover, which Actual sets from the edit's month on.
 */
internal class MonthEdits(
    val own: Map<String, Long> = emptyMap(),
    val merged: Map<String, Long> = emptyMap(),
    val carryovers: Map<String, Boolean> = emptyMap(),
)

/** The queued [mutations] replayed on each of [months], by month id, in queue order. */
internal fun monthEdits(
    months: List<Pair<String, JsonObject>>,
    mutations: List<QueuedBudgetReorder>,
    pendingCategories: List<PendingCategorySummary>,
    groupIds: Map<String, String>,
): List<MonthEdits> {
    val payloads = mutations.map { it to parseQueuePayload(it.payloadJson) }
    return months.map { (monthId, month) ->
        val replay = MonthReplay(month, categoryHomes(month, pendingCategories, groupIds))
        payloads.forEach { (move, payload) -> replay.apply(move, payload, monthId) }
        MonthEdits(replay.own, replay.merged, replay.carryovers)
    }
}

private class MonthReplay(
    month: JsonObject,
    val homes: CategoryHomes,
) {
    val synced =
        month
            .objects(CATEGORY_GROUPS_FIELD)
            .flatMap { it.objects(CATEGORIES_FIELD) }
            .mapNotNull { category -> category.stringValue(ID_FIELD)?.let { it to category.assignedMinor() } }
            .toMap()
    val own = mutableMapOf<String, Long>()
    val merged = mutableMapOf<String, Long>()
    val carryovers = mutableMapOf<String, Boolean>()
    val toBudget = month.longValue(TO_BUDGET_FIELD) ?: 0L
    val syncedHeld = month.longValue(FOR_NEXT_MONTH_FIELD) ?: 0L
    var held = syncedHeld

    fun apply(
        move: QueuedBudgetReorder,
        payload: JsonObject?,
        monthId: String,
    ) {
        if (move.kind in budgetDeleteKinds) {
            merged.transferDeletedBudget(move, synced, homes)
            return
        }
        val editMonth = payload?.stringValue(MONTH_FIELD) ?: return
        if (move.kind == BudgetReorderKind.SET_CATEGORY_CARRYOVER) {
            if (editMonth <= monthId) payload.booleanValue(ENABLED_FIELD)?.let { carryovers[move.itemId] = it }
            return
        }
        if (editMonth == monthId) edit(move, payload)
    }

    fun edit(
        move: QueuedBudgetReorder,
        payload: JsonObject,
    ) {
        when (move.kind) {
            BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
                payload.longValue(AMOUNT_MINOR_FIELD)?.let { set(move.itemId, it) }
            }

            BudgetReorderKind.APPLY_BUDGET_TEMPLATE, BudgetReorderKind.APPLY_GOAL_TEMPLATES -> {
                payload.requiredAssignments().forEach { (id, amount) -> set(id, amount) }
            }

            BudgetReorderKind.MOVE_BUDGET_MONEY -> {
                moveMoney(payload)
            }

            BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH -> {
                held += payload.longValue(AMOUNT_MINOR_FIELD) ?: 0L
            }

            BudgetReorderKind.RESET_BUDGET_HOLD -> {
                held = 0L
            }

            else -> {}
        }
    }

    fun set(
        categoryId: String,
        amount: Long,
    ) {
        own[categoryId] = amount
        merged[categoryId] = amount
    }

    fun moveMoney(payload: JsonObject) {
        val from = payload.stringValue(FROM_CATEGORY_ID_FIELD) ?: return
        val to = payload.stringValue(TO_CATEGORY_ID_FIELD) ?: return
        val requested = payload.longValue(AMOUNT_MINOR_FIELD) ?: return
        val undone = payload.undoneMove()
        val available = toBudget - own.entries.sumOf { (id, amount) -> amount - (synced[id] ?: 0L) } + syncedHeld - held
        val amount = if (undone == null && from == TO_BUDGET_ID) toBudgetCap(requested, available) else requested
        listOf(Triple(from, undone?.toAssigned, -amount), Triple(to, undone?.fromAssigned, amount))
            .filter { it.first != TO_BUDGET_ID }
            .forEach { (categoryId, restored, change) ->
                own[categoryId] = restored ?: ((own[categoryId] ?: synced[categoryId] ?: 0L) + change)
                merged[categoryId] = restored ?: ((merged[categoryId] ?: synced[categoryId] ?: 0L) + change)
            }
    }
}
