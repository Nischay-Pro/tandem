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

/** A month with no queued delete moving a category. */
internal val noTransfers = TransferredMonth(emptyMap(), 0L, 0L, 0L, 0L)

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
 * [months] from the earliest one on this device to the shown one, with [transfers] applied and [edits], what the queued
 * edits make each month before the shown one. Like Actual's sheet, each month the merged category's leftover rolls over by
 * the transfer category's own rollover: in full when it rolls over overspending, else only when positive in an envelope
 * budget and not at all in a tracking one. An envelope budget's overspending that doesn't roll over comes out of the next
 * month's To Budget.
 */
internal fun transferredMonth(
    months: List<JsonObject>,
    transfers: Map<String, String>,
    envelope: Boolean,
    edits: List<MonthEdits>,
): TransferredMonth {
    val rows = months.map { it.monthRows() }
    val monthEdits = rows.indices.map { edits.getOrNull(it) ?: MonthEdits() }
    val current = rows.last()
    val incoming = mutableMapOf<String, TransferredFigures>()
    val overspent = LongArray(rows.size)
    var carried = 0L
    transfers.values.toSet().forEach { target ->
        val sources = transfers.filterValues { it == target }.keys
        val merged = mergedLeftovers(rows, monthEdits, target, sources, envelope)
        val parts = sources.mapNotNull(current::get)
        val correction = merged.last()?.let { it - parts.sumOf(MonthRow::balance) - current.getValue(target).balance } ?: 0L
        carried += correction
        incoming[target] =
            TransferredFigures(
                parts.sumOf(MonthRow::assigned),
                parts.sumOf(MonthRow::activity),
                parts.sumOf(MonthRow::balance) + correction,
            )
        val own = (sources + target).map { ownLeftovers(rows, monthEdits, it, envelope) }
        for (index in 1 until rows.size) {
            val previous = merged[index - 1] ?: continue
            val flags = monthEdits[index - 1].carryovers
            val before = rows[index - 1]
            val unmerged =
                (sources + target).zip(own).sumOf { (id, leftovers) ->
                    leftovers[index - 1]?.let { overspending(it, flags[id] ?: before.getValue(id).carryover) } ?: 0L
                }
            overspent[index] += overspending(previous, flags[target] ?: before.getValue(target).carryover) - unmerged
        }
    }
    val toBudget = if (envelope) overspent.sum() + monthEdits.sumOf { it.freedMinor } else 0L
    val lastMonth = if (envelope) overspent.last() else 0L
    return TransferredMonth(incoming, carried, lastMonth, toBudget - lastMonth, toBudget)
}

private fun overspending(
    leftover: Long,
    carryover: Boolean,
): Long = if (carryover) 0L else minOf(0L, leftover)

private fun carried(
    leftover: Long,
    carryover: Boolean,
    envelope: Boolean,
): Long = if (carryover || (envelope && leftover > 0)) leftover else 0L

private fun mergedLeftovers(
    rows: List<Map<String, MonthRow>>,
    edits: List<MonthEdits>,
    target: String,
    sources: Set<String>,
    envelope: Boolean,
): List<Long?> {
    var previous: Long? = null
    var rollsOver = false
    return rows.mapIndexed { index, month ->
        val row = month[target]?.takeUnless { it.income }
        val parts = listOfNotNull(row) + sources.mapNotNull(month::get)
        val carry = previous?.let { carried(it, rollsOver, envelope) } ?: parts.sumOf { it.balance - it.assigned - it.activity }
        val assigned = edits[index].merged[target] ?: parts.sumOf { it.assigned }
        val merged = row?.let { assigned + parts.sumOf { it.activity } + carry }
        previous = merged
        rollsOver = row?.let { edits[index].carryovers[target] ?: it.carryover } == true
        merged
    }
}

/**
 * [id]'s leftover each month without the queued deletes: its synced balance, changed by the month's queued edits and
 * carried on by its own rollover.
 */
private fun ownLeftovers(
    rows: List<Map<String, MonthRow>>,
    edits: List<MonthEdits>,
    id: String,
    envelope: Boolean,
): List<Long?> {
    var previous: Pair<Long, MonthRow>? = null
    var rollsOver = false
    return rows.mapIndexed { index, month ->
        val row = month[id]
        val entry =
            row?.let { synced ->
                val change =
                    previous?.let { (edited, before) ->
                        carried(edited, rollsOver, envelope) - carried(before.balance, before.carryover, envelope)
                    } ?: 0L
                (synced.balance + (edits[index].own[id] ?: synced.assigned) - synced.assigned + change) to synced
            }
        previous = entry
        rollsOver = row?.let { edits[index].carryovers[id] ?: it.carryover } == true
        entry?.first
    }
}

/** The months on this device before [monthId], oldest first, by id, then [month] itself, for [transferredMonth]. */
internal fun monthsThrough(
    history: List<BudgetRecordEntity>,
    monthId: String,
    month: JsonObject,
): List<Pair<String, JsonObject>> =
    history
        .filter { it.recordId < monthId }
        .sortedBy { it.recordId }
        .mapNotNull { record -> record.recordBody()?.let { record.recordId to it } } + (monthId to month)
