package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.CARRYOVER_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.parseQueuePayload
import kotlinx.serialization.json.JsonObject

/**
 * What the queued edits change in the shown month once they sync. [edits] are the month's own replayed edits, [incoming]
 * what each category's figures gain, from the categories deleted into it and from earlier months' edits carried in, and
 * the other figures how the month's summary changes, with [totals] the change to the envelope sheet's budgeted, spent
 * and balance totals.
 */
internal class MonthChanges(
    val edits: MonthEdits = MonthEdits(),
    val incoming: Map<String, TransferredFigures> = emptyMap(),
    val toBudgetMinor: Long = 0L,
    val incomeAvailableMinor: Long = 0L,
    val lastMonthOverspentMinor: Long = 0L,
    val totals: TotalsChange = TotalsChange(0L, 0L, 0L),
    val totalIncomeMinor: Long = 0L,
)

/** A month with nothing queued. */
internal val noMonthChanges = MonthChanges()

private val carriedEditKinds =
    setOf(
        BudgetReorderKind.SET_CATEGORY_AMOUNT,
        BudgetReorderKind.SET_CATEGORY_CARRYOVER,
        BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
        BudgetReorderKind.APPLY_GOAL_TEMPLATES,
        BudgetReorderKind.MOVE_BUDGET_MONEY,
    )

/**
 * The first month the walk for [monthId] needs: null when no queued edit reaches it from an earlier month, the first
 * month on this device when a delete is queued, as Actual's delete changes every month, else the earliest month with a
 * queued budget or rollover edit.
 */
internal fun monthWalkStart(
    mutations: List<QueuedBudgetReorder>,
    monthId: String,
): String? {
    if (mutations.any { it.kind in budgetDeleteKinds }) return ""
    return mutations
        .filter { it.kind in carriedEditKinds }
        .mapNotNull { parseQueuePayload(it.payloadJson)?.stringValue(MONTH_FIELD) }
        .filter { it < monthId }
        .minOrNull()
}

/** The months of [history] from [monthWalkStart] to before [monthId], oldest first, by id, then [month] itself. */
internal fun walkMonths(
    history: List<BudgetRecordEntity>,
    monthId: String,
    month: JsonObject,
    mutations: List<QueuedBudgetReorder>,
): List<Pair<String, JsonObject>> {
    val start = monthWalkStart(mutations, monthId) ?: return listOf(monthId to month)
    return history
        .filter { it.recordId >= start && it.recordId < monthId }
        .sortedBy { it.recordId }
        .mapNotNull { record -> record.recordBody()?.let { record.recordId to it } } + (monthId to month)
}

/**
 * Walks [months], the last one shown, as Actual's sheet runs once [mutations] sync. Each spending category's leftover is
 * its budget, its spending and what it carries in: last month's leftover in full when it rolls over, else only when
 * positive in an envelope budget and not at all in a tracking one. A delete with a transfer category merges the deleted
 * categories into it, its budget set in every month as Actual's doTransfer sets it, and a delete without one drops the
 * category from every total. An envelope budget's To Budget changes by the budgets and the overspending that doesn't roll
 * over, month after month.
 */
internal fun monthChanges(
    months: List<Pair<String, JsonObject>>,
    mutations: List<QueuedBudgetReorder>,
    pendingCategories: List<PendingCategorySummary>,
    groupIds: Map<String, String>,
    envelope: Boolean,
): MonthChanges = MonthWalk(mutations, pendingCategories, groupIds, envelope, months.last().second).run(months)

private class MonthRow(
    val assigned: Long,
    val activity: Long,
    val balance: Long,
    val carryover: Boolean,
    val income: Boolean,
    val hidden: Boolean,
) {
    val carryIn: Long get() = balance - assigned - activity
}

private fun JsonObject.monthRows(): Map<String, MonthRow> =
    objects(CATEGORY_GROUPS_FIELD)
        .flatMap { group ->
            group.objects(CATEGORIES_FIELD).mapNotNull { category ->
                val id = category.stringValue(ID_FIELD) ?: return@mapNotNull null
                val assigned = category.assignedMinor()
                val activity = category.activityMinor()
                id to
                    MonthRow(
                        assigned = assigned,
                        activity = activity,
                        balance = category.longValue(BALANCE_FIELD) ?: (assigned + activity),
                        carryover = category.booleanValue(CARRYOVER_FIELD) == true,
                        income = group.isIncomeGroup() == true,
                        hidden = category.isHiddenCategory(null),
                    )
            }
        }.toMap()

private class Leftover(
    val leftover: Long,
    val carryover: Boolean,
    val carryIn: Long,
)

private class WalkedMonth(
    val rows: Map<String, MonthRow>,
    val edits: MonthEdits,
    val leftovers: Map<String, Leftover>,
    val overspent: Long,
    val income: Long,
    val budgeted: Long,
)

private class MonthWalk(
    mutations: List<QueuedBudgetReorder>,
    val pendingCategories: List<PendingCategorySummary>,
    val groupIds: Map<String, String>,
    val envelope: Boolean,
    shown: JsonObject,
) {
    val payloads = mutations.map { it to parseQueuePayload(it.payloadJson) }
    val homes = categoryHomes(shown, pendingCategories, groupIds)
    val deleted = deletedCategoryIds(mutations, homes.groupOf)
    val transfers = pendingCategoryTransfers(mutations, homes.groupOf).filterValues { it !in deleted }
    val gone = deleted - transfers.keys
    val parts = transfers.entries.groupBy({ it.value }, { it.key }).mapValues { (target, sources) -> sources.toSet() + target }
    var carried = 0L
    var previous: WalkedMonth? = null

    fun run(months: List<Pair<String, JsonObject>>): MonthChanges {
        months.dropLast(1).forEach { (monthId, month) ->
            val walked = walk(monthId, month)
            if (envelope) carried += walked.budgeted + walked.overspent + walked.income
            previous = walked
        }
        val (monthId, month) = months.last()
        return shown(walk(monthId, month))
    }

    fun walk(
        monthId: String,
        month: JsonObject,
    ): WalkedMonth {
        val rows = month.monthRows()
        val overspent = previous?.takeIf { envelope }?.let { overspentChange(it) } ?: 0L
        val income = -gone.sumOf { id -> rows[id]?.takeIf { it.income && (envelope || !it.hidden) }?.activity ?: 0L }
        val edits = monthEdits(monthId, month, payloads, categoryHomes(month, pendingCategories, groupIds), carried + overspent + income)
        val survivors =
            (rows.filterValues { !it.income }.keys + parts.keys + edits.merged.keys)
                .filter { it !in gone && it !in transfers && !(rows[it]?.income ?: (homes.groupOf[it] in homes.incomeGroupIds)) }
        val budgeted =
            rows.values.filterNot { it.income }.sumOf { it.assigned } - survivors.sumOf { edits.merged[it] ?: rows[it]?.assigned ?: 0L }
        val leftovers = survivors.mapNotNull { id -> leftover(id, rows, edits)?.let { id to it } }.toMap()
        return WalkedMonth(rows, edits, leftovers, overspent, income, budgeted)
    }

    fun leftover(
        id: String,
        rows: Map<String, MonthRow>,
        edits: MonthEdits,
    ): Leftover? {
        val present = (parts[id] ?: setOf(id)).mapNotNull(rows::get)
        if (present.isEmpty()) return null
        val carryIn = previous?.leftovers?.get(id)?.let { rolledOver(it.leftover, it.carryover, envelope) } ?: present.sumOf { it.carryIn }
        val budget = edits.merged[id] ?: rows[id]?.assigned ?: 0L
        val carryover = (edits.carryovers[id] ?: rows[id]?.carryover) == true
        return Leftover(budget + present.sumOf { it.activity } + carryIn, carryover, carryIn)
    }

    fun overspentChange(before: WalkedMonth): Long {
        val edited = before.leftovers.values.sumOf { overspending(it.leftover, it.carryover) }
        return edited - before.rows.values.sumOf { if (it.income) 0L else overspending(it.balance, it.carryover) }
    }

    fun shown(month: WalkedMonth): MonthChanges {
        val rows = month.rows
        val carry =
            month.leftovers.mapValues { (id, left) ->
                left.carryIn - (parts[id] ?: setOf(id)).sumOf { rows[it]?.carryIn ?: 0L }
            }
        val merged =
            parts.mapValues { (target, all) ->
                val sources = (all - target).mapNotNull(rows::get)
                TransferredFigures(
                    sources.sumOf { it.assigned },
                    sources.sumOf { it.activity },
                    sources.sumOf { it.balance } + (carry[target] ?: 0L),
                )
            }
        val goneRows = gone.mapNotNull(rows::get).filterNot { it.income }
        val goneBudget = if (envelope) goneRows.sumOf { it.assigned } else 0L
        val totals =
            if (envelope) {
                TotalsChange(goneBudget, -goneRows.sumOf { it.activity }, carry.values.sum() - goneRows.sumOf { it.balance })
            } else {
                TotalsChange(0L, 0L, 0L)
            }
        return MonthChanges(
            edits = month.edits,
            incoming = carry.filterValues { it != 0L }.mapValues { TransferredFigures(0L, 0L, it.value) } + merged,
            toBudgetMinor = carried + month.overspent + month.income + goneBudget,
            incomeAvailableMinor = carried + month.income,
            lastMonthOverspentMinor = month.overspent,
            totals = totals,
            totalIncomeMinor = month.income,
        )
    }
}

private fun deletedCategoryIds(
    mutations: List<QueuedBudgetReorder>,
    groupOf: Map<String, String>,
): Set<String> =
    mutations.flatMapTo(mutableSetOf()) { move ->
        when (move.kind) {
            BudgetReorderKind.DELETE_CATEGORY -> setOf(move.itemId)
            BudgetReorderKind.DELETE_CATEGORY_GROUP -> groupOf.filterValues { it == move.itemId }.keys
            else -> emptySet()
        }
    }

private fun overspending(
    leftover: Long,
    carryover: Boolean,
): Long = if (carryover) 0L else minOf(0L, leftover)

private fun rolledOver(
    leftover: Long,
    carryover: Boolean,
    envelope: Boolean,
): Long = if (carryover || (envelope && leftover > 0)) leftover else 0L
