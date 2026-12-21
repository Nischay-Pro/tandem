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
import app.tandemforactual.ui.core.session.requiredAssignments
import app.tandemforactual.ui.core.session.undoneMove
import kotlinx.serialization.json.JsonObject

/**
 * A month's budgets and rollovers once the queued edits sync. [merged] is each edited category's budget, with queued
 * deletes moving budgets into their transfer categories in queue order, and [carryovers] each category's rollover, which
 * Actual sets from the edit's month on. [held] is what's held for next month when [holdChanged] says a queued hold or
 * reset changes it.
 */
internal class MonthEdits(
    val merged: Map<String, Long> = emptyMap(),
    val carryovers: Map<String, Boolean> = emptyMap(),
    val held: Long = 0L,
    val holdChanged: Boolean = false,
)

/** What's held for next month after holding [amount] with [toBudget] available, as Actual's holdForNextMonth clamps it. */
internal fun heldAfterHold(
    toBudget: Long,
    held: Long,
    amount: Long,
): Long = if (toBudget > 0L) held + minOf(maxOf(amount, -held), toBudget) else held

/**
 * The queued [edits] replayed on [month], [monthId], in queue order. [carried] is how much the earlier months' edits
 * change the month's To Budget, which caps holds and moves out of To Budget.
 */
internal fun monthEdits(
    monthId: String,
    month: JsonObject,
    edits: List<Pair<QueuedBudgetReorder, JsonObject?>>,
    homes: CategoryHomes,
    carried: Long,
): MonthEdits {
    val replay = MonthReplay(month, homes, carried)
    edits.forEach { (move, payload) -> replay.apply(move, payload, monthId) }
    return MonthEdits(replay.merged, replay.carryovers, replay.held, replay.holdChanged)
}

private class MonthReplay(
    month: JsonObject,
    val homes: CategoryHomes,
    carried: Long,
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
    val toBudget = (month.longValue(TO_BUDGET_FIELD) ?: 0L) + carried
    val syncedHeld = month.longValue(FOR_NEXT_MONTH_FIELD) ?: 0L
    var held = syncedHeld
    var holdChanged = false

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
                held = heldAfterHold(available(), held, payload.longValue(AMOUNT_MINOR_FIELD) ?: 0L)
                holdChanged = true
            }

            BudgetReorderKind.RESET_BUDGET_HOLD -> {
                held = 0L
                holdChanged = true
            }

            else -> {}
        }
    }

    fun available(): Long = toBudget - own.entries.sumOf { (id, amount) -> amount - (synced[id] ?: 0L) } + syncedHeld - held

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
        val amount = if (undone == null && from == TO_BUDGET_ID) toBudgetCap(requested, available()) else requested
        listOf(Triple(from, undone?.toAssigned, -amount), Triple(to, undone?.fromAssigned, amount))
            .filter { it.first != TO_BUDGET_ID }
            .forEach { (categoryId, restored, change) ->
                own[categoryId] = restored ?: ((own[categoryId] ?: synced[categoryId] ?: 0L) + change)
                merged[categoryId] = restored ?: ((merged[categoryId] ?: synced[categoryId] ?: 0L) + change)
            }
    }
}
