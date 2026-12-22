package app.tandemforactual.data.queued

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A month's summary figures once the queued edits sync; each is null when the synced month doesn't have it.
 * [heldMinor] is what's held for next month, Actual's `buffered-selected`, and [heldByHandMinor] the part held by hand.
 */
class QueuedMonthTotals(
    val toBudgetMinor: Long?,
    val incomeAvailableMinor: Long?,
    val totalBudgetedMinor: Long?,
    val totalSpentMinor: Long?,
    val totalBalanceMinor: Long?,
    val heldMinor: Long?,
    val heldByHandMinor: Long?,
    val heldPending: Boolean,
    val totalIncomeMinor: Long?,
    val lastMonthOverspentMinor: Long?,
)

/**
 * [month]'s figures with [changes] applied. [assignedDelta] is how much the shown expense categories' budgets change,
 * and [tracking] a tracking budget's change to its totals, which count only shown categories; an envelope budget's
 * totals follow its sheet.
 */
fun queuedMonthTotals(
    month: JsonObject,
    changes: MonthChanges,
    assignedDelta: Long,
    tracking: TotalsChange?,
): QueuedMonthTotals {
    val sheet = changes.totals
    val totals = tracking ?: TotalsChange(sheet.budgetedMinor - assignedDelta, sheet.spentMinor, assignedDelta + sheet.balanceMinor)
    val syncedHeld = month.long(FOR_NEXT_MONTH_FIELD)
    val held = changes.edits.held.takeIf { changes.edits.holdChanged }
    val heldChange = held?.let { (syncedHeld ?: 0L) - it } ?: 0L
    return QueuedMonthTotals(
        toBudgetMinor = month.long(TO_BUDGET_FIELD)?.minus(assignedDelta)?.plus(heldChange + changes.toBudgetMinor),
        incomeAvailableMinor = month.long(INCOME_AVAILABLE_FIELD)?.plus(changes.incomeAvailableMinor),
        totalBudgetedMinor = month.long(TOTAL_BUDGETED_FIELD)?.plus(totals.budgetedMinor),
        totalSpentMinor = month.long(TOTAL_SPENT_FIELD)?.plus(totals.spentMinor),
        totalBalanceMinor = month.long(TOTAL_BALANCE_FIELD)?.plus(totals.balanceMinor),
        heldMinor = held ?: syncedHeld,
        heldByHandMinor = changes.edits.heldByHand.takeIf { changes.edits.holdChanged } ?: month.long(HELD_BY_HAND_FIELD) ?: syncedHeld,
        heldPending = changes.edits.holdChanged,
        totalIncomeMinor = month.long(TOTAL_INCOME_FIELD)?.plus(changes.totalIncomeMinor),
        lastMonthOverspentMinor = month.long(LAST_MONTH_OVERSPENT_FIELD)?.plus(changes.lastMonthOverspentMinor),
    )
}

/**
 * [this], the synced record of [monthId], as it reads once [edits] sync, for the surfaces that show a month's figures
 * without the app: each category's budget, spending, balance and rollover, with deleted categories gone, and the month's
 * totals. [history] holds the budget's month records, read only when [monthWalkStart] needs them.
 */
fun JsonObject.withQueuedEdits(
    monthId: String,
    edits: List<QueuedBudgetEdit>,
    history: List<BudgetRecordEntity>,
): JsonObject {
    if (edits.isEmpty()) return this
    val envelope = long(TO_BUDGET_FIELD) != null
    val changes = monthChanges(walkMonths(history, monthId, this, edits), edits, emptyMap(), emptyMap(), envelope)
    return QueuedMonthPatch(this, changes, envelope).patched()
}

private class QueuedMonthPatch(
    val month: JsonObject,
    val changes: MonthChanges,
    val envelope: Boolean,
) {
    private var assignedDelta = 0L
    private var budgeted = 0L
    private var spent = 0L
    private var balance = 0L

    fun patched(): JsonObject {
        val groups = month.objects(CATEGORY_GROUPS_FIELD).map(::group)
        if (envelope) assignedDelta += pendingBudgets()
        val totals = queuedMonthTotals(month, changes, assignedDelta, TotalsChange(budgeted, spent, balance).takeUnless { envelope })
        val figures =
            listOf(
                TO_BUDGET_FIELD to totals.toBudgetMinor,
                INCOME_AVAILABLE_FIELD to totals.incomeAvailableMinor,
                TOTAL_BUDGETED_FIELD to totals.totalBudgetedMinor,
                TOTAL_SPENT_FIELD to totals.totalSpentMinor,
                TOTAL_BALANCE_FIELD to totals.totalBalanceMinor,
                FOR_NEXT_MONTH_FIELD to totals.heldMinor,
                HELD_BY_HAND_FIELD to totals.heldByHandMinor?.takeIf { HELD_BY_HAND_FIELD in month },
                TOTAL_INCOME_FIELD to totals.totalIncomeMinor,
                LAST_MONTH_OVERSPENT_FIELD to totals.lastMonthOverspentMinor,
            ).mapNotNull { (field, value) -> value?.let { field to JsonPrimitive(it) } }
        return JsonObject(month + figures + (CATEGORY_GROUPS_FIELD to JsonArray(groups)))
    }

    fun pendingBudgets(): Long {
        val synced =
            month
                .objects(CATEGORY_GROUPS_FIELD)
                .flatMap { it.objects(CATEGORIES_FIELD) }
                .mapNotNull { it.text(ID_FIELD) }
                .toSet()
        return changes.edits.merged
            .filterKeys { it !in synced && it !in changes.deleted }
            .entries
            .sumOf { (id, amount) -> amount - (changes.incoming[id]?.assignedMinor ?: 0L) }
    }

    fun group(group: JsonObject): JsonObject {
        val income = group.isIncomeGroup() == true
        val shown = !income && group.flag(HIDDEN_FIELD) != true
        val categories =
            group.objects(CATEGORIES_FIELD).mapNotNull { category ->
                val gone = category.text(ID_FIELD) in changes.deleted
                if (shown && !category.isHiddenCategory()) count(category, -1L)
                category.takeUnless { gone }?.let { category(it, income) }?.also { if (shown && !it.isHiddenCategory()) count(it, 1L) }
            }
        return JsonObject(group + (CATEGORIES_FIELD to JsonArray(categories)))
    }

    fun category(
        category: JsonObject,
        income: Boolean,
    ): JsonObject {
        val id = category.text(ID_FIELD) ?: return category
        val carryover = changes.edits.carryovers[id] ?: category.flag(CARRYOVER_FIELD)
        val figures = category.withIncoming(changes.incoming[id])
        if (income && envelope) {
            return JsonObject(
                category +
                    listOfNotNull(
                        RECEIVED_FIELD to JsonPrimitive(figures.activityMinor),
                        carryover?.let {
                            CARRYOVER_FIELD to
                                JsonPrimitive(it)
                        },
                    ),
            )
        }
        val assigned = changes.edits.merged[id] ?: figures.assignedMinor
        if (!income && (envelope || !category.isHiddenCategory())) assignedDelta += assigned - figures.assignedMinor
        return JsonObject(
            category +
                listOfNotNull(
                    category.field(BUDGETED_FIELD, ASSIGNED_FIELD) to JsonPrimitive(assigned),
                    category.field(ACTIVITY_FIELD, SPENT_FIELD) to JsonPrimitive(figures.activityMinor),
                    BALANCE_FIELD to JsonPrimitive(figures.balanceMinor + (assigned - figures.assignedMinor)),
                    carryover?.let { CARRYOVER_FIELD to JsonPrimitive(it) },
                ),
        )
    }

    fun count(
        category: JsonObject,
        sign: Long,
    ) {
        budgeted += sign * category.assignedMinor()
        spent += sign * category.activityMinor()
        balance += sign * category.balanceMinor()
    }
}

/** The field [this] keeps a figure in: [preferred] unless only [other] is there. */
private fun JsonObject.field(
    preferred: String,
    other: String,
): String = if (preferred !in this && other in this) other else preferred
