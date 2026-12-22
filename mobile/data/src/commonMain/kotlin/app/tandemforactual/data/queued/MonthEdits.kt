package app.tandemforactual.data.queued

import app.tandemforactual.data.actual.ACTUAL_TO_BUDGET_ID
import kotlinx.serialization.json.JsonObject

/**
 * A month's budgets and rollovers once the queued edits sync. [merged] is each edited category's budget, with queued
 * deletes moving budgets into their transfer categories in queue order, and [carryovers] each category's rollover, which
 * Actual sets from the edit's month on. [held] is what's held for next month, Actual's `buffered-selected`, when
 * [holdChanged] says the queued edits change it: the amount held by hand, else what income categories set to hold their
 * money received, [heldByHand] the part held by hand and [autoHeld] Actual's `buffered-auto`, null with nothing replayed.
 */
class MonthEdits(
    val merged: Map<String, Long> = emptyMap(),
    val carryovers: Map<String, Boolean> = emptyMap(),
    val held: Long = 0L,
    val holdChanged: Boolean = false,
    val heldByHand: Long = 0L,
    val autoHeld: Long? = null,
)

/**
 * What Actual works out from the budget as it stands when it reaches an edit, by operation: [caps] what each hold and
 * move out of To budget comes to, and [copies] the budgets each Copy last month writes.
 */
internal class ReachedAmounts {
    val caps = mutableMapOf<String, Long>()
    val copies = mutableMapOf<String, Map<String, Long>>()
}

/** What's held for next month after holding [amount] with [toBudget] available, as Actual's holdForNextMonth clamps it. */
fun heldAfterHold(
    toBudget: Long,
    held: Long,
    amount: Long,
): Long = if (toBudget > 0L) held + minOf(maxOf(amount, -held), toBudget) else held

/** What a move of [requestedMinor] out of To budget moves: no more than To budget has, and nothing when it has none. */
fun toBudgetCap(
    requestedMinor: Long,
    toBudgetMinor: Long?,
): Long = requestedMinor.coerceAtMost(toBudgetMinor ?: 0L).coerceAtLeast(0L)

/**
 * The categories [edits] give a budget row in [monthId] once they sync: Actual's setBudget writes one for a budget,
 * template, copy or move in the month, setCategoryCarryover one in every month from the rollover change on, and doTransfer
 * one for a delete's transfer category in every month.
 */
fun queuedBudgetRows(
    edits: List<QueuedBudgetEdit>,
    monthId: String,
): Set<String> =
    edits.withoutUndoneDeletes().flatMapTo(mutableSetOf()) { edit ->
        val month = edit.month.orEmpty()
        when (edit.kind) {
            QueuedEditKind.SET_CATEGORY_CARRYOVER -> listOf(edit.itemId).filter { month.isNotEmpty() && month <= monthId }
            QueuedEditKind.DELETE_CATEGORY, QueuedEditKind.DELETE_CATEGORY_GROUP -> listOfNotNull(edit.targetId)
            else -> edit.budgetedCategories().filter { month == monthId }
        }
    }

private fun QueuedBudgetEdit.budgetedCategories(): List<String> {
    val body = payload ?: return emptyList()
    return when (kind) {
        QueuedEditKind.SET_CATEGORY_AMOUNT -> {
            listOf(itemId)
        }

        QueuedEditKind.APPLY_BUDGET_TEMPLATE, QueuedEditKind.APPLY_GOAL_TEMPLATES -> {
            body.queuedAssignments().map { it.first }
        }

        QueuedEditKind.MOVE_BUDGET_MONEY -> {
            listOfNotNull(body.text(FROM_CATEGORY_ID_FIELD), body.text(TO_CATEGORY_ID_FIELD)) -
                ACTUAL_TO_BUDGET_ID
        }

        QueuedEditKind.COPY_BUDGET_MONTH -> {
            body.queuedCopiedCategories()
        }

        else -> {
            emptyList()
        }
    }
}

/** The edits whose amount Actual works out from To budget when it applies them. */
internal fun QueuedBudgetEdit.capped(): Boolean {
    if (kind == QueuedEditKind.HOLD_BUDGET_NEXT_MONTH) return true
    val body = payload ?: return false
    return kind == QueuedEditKind.MOVE_BUDGET_MONEY && body.text(FROM_CATEGORY_ID_FIELD) == ACTUAL_TO_BUDGET_ID &&
        body.queuedUndoneMove() == null
}

/**
 * The queued [edits] replayed on [month], [monthId], in queue order. [carried] is how much the earlier months' edits
 * change the month's To Budget. [reached] holds what Actual works out at each edit's point in the queue; a cap not yet
 * there is worked out here and kept. [waiting] is what waiting transactions add to each category's activity, which an
 * income category set to hold its money holds too.
 */
internal fun monthEdits(
    monthId: String,
    month: JsonObject,
    edits: List<QueuedBudgetEdit>,
    homes: CategoryHomes,
    carried: Long,
    reached: ReachedAmounts,
    waiting: Map<String, Long> = emptyMap(),
): MonthEdits {
    val replay = MonthReplay(month, homes, carried, reached, waiting)
    edits.forEach { replay.apply(it, monthId) }
    return MonthEdits(replay.merged, replay.carryovers, replay.held, replay.holdChanged, replay.byHand, replay.autoHeld())
}

private class MonthReplay(
    month: JsonObject,
    val homes: CategoryHomes,
    carried: Long,
    val reached: ReachedAmounts,
    waiting: Map<String, Long>,
) {
    private val synced =
        month
            .objects(CATEGORY_GROUPS_FIELD)
            .flatMap { it.objects(CATEGORIES_FIELD) }
            .mapNotNull { category -> category.text(ID_FIELD)?.let { it to category.assignedMinor() } }
            .toMap()
    private val income =
        homes.groupOf
            .filterValues { it in homes.incomeGroupIds }
            .keys
            .toSet()
    val merged = mutableMapOf<String, Long>()
    val deleted = mutableSetOf<String>()
    val carryovers = mutableMapOf<String, Boolean>()
    val toBudget = (month.long(TO_BUDGET_FIELD) ?: 0L) + carried
    val syncedHeld = month.long(FOR_NEXT_MONTH_FIELD) ?: 0L
    val heldByHand = month.long(HELD_BY_HAND_FIELD)
    val incomeRows = month.incomeRows().mapValues { (id, row) -> (row.first + (waiting[id] ?: 0L)) to row.second }
    var byHand = heldByHand ?: syncedHeld
    private var holdEdited = false
    val held: Long
        get() = if (byHand != 0L) byHand else autoHeld()
    val holdChanged: Boolean
        get() = holdEdited || held != syncedHeld

    val movedTo = mutableMapOf<String, String>()

    /**
     * Actual's `buffered-auto`: what the income categories set to hold their money for next month received, with a
     * deleted category's income counted where its transactions go.
     */
    fun autoHeld(): Long = incomeRows.entries.sumOf { (id, row) -> if (holds(home(id))) row.first else 0L }

    fun home(id: String): String = generateSequence(id) { movedTo[it] }.take(movedTo.size + 1).last()

    fun holds(id: String): Boolean = id !in deleted && (carryovers[id] ?: incomeRows[id]?.second ?: false)

    fun apply(
        edit: QueuedBudgetEdit,
        monthId: String,
    ) {
        if (edit.kind in deleteKinds) {
            val removed = merged.transferDeletedBudget(edit, synced, homes)
            deleted += removed
            edit.targetId?.let { target -> removed.forEach { movedTo[it] = target } }
            return
        }
        val payload = edit.payload ?: return
        val editMonth = payload.text(MONTH_FIELD) ?: return
        if (edit.kind == QueuedEditKind.SET_CATEGORY_CARRYOVER) {
            val enabled = payload.flag(ENABLED_FIELD) ?: return
            if (editMonth <= monthId) carryovers[edit.itemId] = enabled
            if (enabled && editMonth == monthId && edit.itemId in incomeRows) resetHold()
            return
        }
        if (editMonth == monthId) edit(edit, payload)
    }

    /** Releases what's held by hand, as a reset does and as turning on an income category's hold does in its month. */
    fun resetHold() {
        byHand = 0L
        holdEdited = true
    }

    fun edit(
        edit: QueuedBudgetEdit,
        payload: JsonObject,
    ) {
        when (edit.kind) {
            QueuedEditKind.SET_CATEGORY_AMOUNT -> {
                payload.long(AMOUNT_MINOR_FIELD)?.let { merged[edit.itemId] = it }
            }

            QueuedEditKind.APPLY_BUDGET_TEMPLATE, QueuedEditKind.APPLY_GOAL_TEMPLATES -> {
                payload.queuedAssignments().forEach { (id, amount) -> merged[id] = amount }
            }

            QueuedEditKind.MOVE_BUDGET_MONEY -> {
                moveMoney(edit, payload)
            }

            QueuedEditKind.HOLD_BUDGET_NEXT_MONTH -> {
                val amount = payload.long(AMOUNT_MINOR_FIELD) ?: 0L
                byHand += reached.caps.getOrPut(edit.operationId) { heldAfterHold(available(), byHand, amount) - byHand }
                holdEdited = true
            }

            QueuedEditKind.RESET_BUDGET_HOLD -> {
                resetHold()
            }

            QueuedEditKind.RESET_INCOME_CARRYOVER -> {
                incomeRows.keys.forEach { carryovers[it] = false }
            }

            QueuedEditKind.COPY_BUDGET_MONTH -> {
                merged += reached.copies[edit.operationId].orEmpty()
            }

            else -> {}
        }
    }

    /**
     * To Budget at this point of the replay: the month's own, less what its edits budget in expense categories, plus the
     * budgets of expense categories deleted so far, which a delete gives back or moves into the transfer category.
     */
    fun available(): Long {
        val budgeted = merged.filterKeys { it !in deleted && it !in income }.entries.sumOf { (id, amount) -> amount - (synced[id] ?: 0L) }
        val released = deleted.filterNot { it in income }.sumOf { synced[it] ?: 0L }
        return toBudget - budgeted + released + syncedHeld - held
    }

    fun moveMoney(
        edit: QueuedBudgetEdit,
        payload: JsonObject,
    ) {
        val from = payload.text(FROM_CATEGORY_ID_FIELD) ?: return
        val to = payload.text(TO_CATEGORY_ID_FIELD) ?: return
        val requested = payload.long(AMOUNT_MINOR_FIELD) ?: return
        val undone = payload.queuedUndoneMove()
        val amount = if (edit.capped()) reached.caps.getOrPut(edit.operationId) { toBudgetCap(requested, available()) } else requested
        listOf(Triple(from, undone?.toAssigned, -amount), Triple(to, undone?.fromAssigned, amount))
            .filter { it.first != ACTUAL_TO_BUDGET_ID }
            .forEach { (categoryId, restored, change) ->
                merged[categoryId] = restored ?: ((merged[categoryId] ?: synced[categoryId] ?: 0L) + change)
            }
    }
}

/** What the synced month holds for next month automatically, Actual's `buffered-auto`. */
internal fun JsonObject.autoHeldMinor(): Long = incomeRows().values.sumOf { (received, holds) -> if (holds) received else 0L }

/** Each income category's money received and whether it holds it for next month, none unless it's an envelope month with its hold. */
private fun JsonObject.incomeRows(): Map<String, Pair<Long, Boolean>> =
    objects(CATEGORY_GROUPS_FIELD)
        .takeIf { long(HELD_BY_HAND_FIELD) != null }
        .orEmpty()
        .flatMap { it.objects(CATEGORIES_FIELD) }
        .filter { it.flag(IS_INCOME_COLUMN) == true }
        .mapNotNull { category ->
            category.text(ID_FIELD)?.let {
                it to
                    (category.activityMinor() to (category.flag(CARRYOVER_FIELD) == true))
            }
        }.toMap()
