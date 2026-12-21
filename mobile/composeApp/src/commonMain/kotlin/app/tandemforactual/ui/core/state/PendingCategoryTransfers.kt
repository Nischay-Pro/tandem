package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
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

/** [this] synced month category's figures with [incoming] added, what deleted categories and earlier months' edits bring it. */
internal fun JsonObject.withIncoming(incoming: TransferredFigures?): TransferredFigures {
    val assigned = assignedMinor()
    val activity = activityMinor()
    return TransferredFigures(
        assigned + (incoming?.assignedMinor ?: 0L),
        activity + (incoming?.activityMinor ?: 0L),
        (longValue(BALANCE_FIELD) ?: (assigned + activity)) + (incoming?.balanceMinor ?: 0L),
    )
}

/**
 * What a category takes in for the month from the categories deleted into it and from earlier months' edits carried in,
 * in the synced month's figures.
 */
internal class TransferredFigures(
    val assignedMinor: Long,
    val activityMinor: Long,
    val balanceMinor: Long,
)
