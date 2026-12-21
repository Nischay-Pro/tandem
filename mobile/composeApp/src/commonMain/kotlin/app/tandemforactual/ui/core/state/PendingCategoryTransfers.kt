package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.CARRYOVER_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.withoutUndoneDeletes
import kotlinx.serialization.json.JsonObject

/**
 * Where each category's transactions go once the queued deletes sync, as Actual's category mapping sends them: a delete
 * with a transfer category sends the category there, along with every category already sent to it, and a group delete
 * does so for each category the group has held. [groupOf] is each category's group.
 */
internal fun pendingCategoryTransfers(
    moves: List<QueuedBudgetReorder>,
    groupOf: Map<String, String>,
): Map<String, String> {
    val targets = mutableMapOf<String, String>()
    moves.withoutUndoneDeletes().forEach { move ->
        val transferId = move.targetId ?: return@forEach
        val sources =
            when (move.kind) {
                BudgetReorderKind.DELETE_CATEGORY -> setOf(move.itemId)
                BudgetReorderKind.DELETE_CATEGORY_GROUP -> groupOf.filterValues { it == move.itemId }.keys
                else -> emptySet()
            }
        sources.filter { it != transferId }.forEach { source ->
            targets.entries.filter { it.value == source }.forEach { it.setValue(transferId) }
            targets[source] = transferId
        }
    }
    return targets
}

/** Each category's group from its record, with queued moves to other groups applied. */
internal fun categoryGroupIds(
    categoryRecords: List<BudgetRecordEntity>,
    groupIdOverrides: Map<String, String>,
): Map<String, String> =
    categoryRecords
        .mapNotNull { record ->
            val body = record.recordBody()
            val groupId =
                groupIdOverrides[record.recordId] ?: body?.stringValue(GROUP_FIELD) ?: body?.stringValue(CAT_GROUP_COLUMN)
                    ?: body?.stringValue(GROUP_ID_COLUMN)
            groupId?.let { record.recordId to it }
        }.toMap()

/** [this] synced month category's figures with [incoming] added, what deleted categories bring it. */
internal fun JsonObject.withIncoming(incoming: TransferredFigures?): TransferredFigures {
    val assigned = assignedMinor()
    val activity = activityMinor()
    return TransferredFigures(
        assigned + (incoming?.assignedMinor ?: 0L),
        activity + (incoming?.activityMinor ?: 0L),
        (longValue(BALANCE_FIELD) ?: (assigned + activity)) + (incoming?.balanceMinor ?: 0L),
    )
}

/** What a transfer category takes in for the month from the categories deleted into it, in the synced month's figures. */
internal class TransferredFigures(
    val assignedMinor: Long,
    val activityMinor: Long,
    val balanceMinor: Long,
)

/**
 * A month as it stands once queued deletes move categories into their transfer categories. [incoming] is what each
 * transfer category takes in, its balance carried as Actual's sheet carries the merged category from month to month; the
 * other figures are how the month's totals change with that carrying.
 */
internal class TransferredMonth(
    val incoming: Map<String, TransferredFigures>,
    val totalBalanceMinor: Long,
    val lastMonthOverspentMinor: Long,
    val incomeAvailableMinor: Long,
    val toBudgetMinor: Long,
)

private class MonthRow(
    val assigned: Long,
    val activity: Long,
    val balance: Long,
    val carryover: Boolean,
    val income: Boolean,
)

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
                    )
            }
        }.toMap()

/**
 * [months] from the earliest one on this device to the shown one, with [transfers] applied. Like Actual's sheet, each
 * month the merged category's leftover rolls over by the transfer category's own rollover: in full when it rolls over
 * overspending, else only when positive in an envelope budget and not at all in a tracking one. An envelope budget's
 * overspending that doesn't roll over comes out of the next month's To Budget.
 */
internal fun transferredMonth(
    months: List<JsonObject>,
    transfers: Map<String, String>,
    envelope: Boolean,
): TransferredMonth {
    val rows = months.map { it.monthRows() }
    val current = rows.last()
    val incoming = mutableMapOf<String, TransferredFigures>()
    val overspent = LongArray(rows.size)
    var carried = 0L
    transfers.values.toSet().forEach { target ->
        val sources = transfers.filterValues { it == target }.keys
        val merged = mergedLeftovers(rows, target, sources, envelope)
        val parts = sources.mapNotNull(current::get)
        val correction = merged.last()?.let { it - parts.sumOf(MonthRow::balance) - current.getValue(target).balance } ?: 0L
        carried += correction
        incoming[target] =
            TransferredFigures(
                parts.sumOf(MonthRow::assigned),
                parts.sumOf(MonthRow::activity),
                parts.sumOf(MonthRow::balance) + correction,
            )
        for (index in 1 until rows.size) {
            val previous = merged[index - 1] ?: continue
            val before = rows[index - 1]
            val unmerged = (sources + target).mapNotNull(before::get).sumOf { overspending(it.balance, it.carryover) }
            overspent[index] += overspending(previous, before.getValue(target).carryover) - unmerged
        }
    }
    val toBudget = if (envelope) overspent.sum() else 0L
    val lastMonth = if (envelope) overspent.last() else 0L
    return TransferredMonth(incoming, carried, lastMonth, toBudget - lastMonth, toBudget)
}

private fun overspending(
    leftover: Long,
    carryover: Boolean,
): Long = if (carryover) 0L else minOf(0L, leftover)

private fun mergedLeftovers(
    rows: List<Map<String, MonthRow>>,
    target: String,
    sources: Set<String>,
    envelope: Boolean,
): List<Long?> {
    var previous: Long? = null
    var rollsOver = false
    return rows.map { month ->
        val row = month[target]?.takeUnless { it.income }
        val parts = listOfNotNull(row) + sources.mapNotNull(month::get)
        val carried =
            previous?.let { leftover -> if (rollsOver || (envelope && leftover > 0)) leftover else 0L }
                ?: parts.sumOf { it.balance - it.assigned - it.activity }
        val merged = row?.let { parts.sumOf { it.assigned + it.activity } + carried }
        previous = merged
        rollsOver = row?.carryover == true
        merged
    }
}

/** The months on this device before [monthId], oldest first, then [month] itself, for [transferredMonth]. */
internal fun monthsThrough(
    history: List<BudgetRecordEntity>,
    monthId: String,
    month: JsonObject,
): List<JsonObject> = history.filter { it.recordId < monthId }.sortedBy { it.recordId }.mapNotNull { it.recordBody() } + month
