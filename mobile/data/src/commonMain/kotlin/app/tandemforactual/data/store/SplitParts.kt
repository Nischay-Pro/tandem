package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordDao
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlinx.serialization.json.JsonObject

internal const val PARENT_ID_FIELD = "parentId"

/**
 * Counts a split whose parts are all deleted as one transaction, as Actual makes it, and as a split again when [part]
 * is back. A split with a change of its own waiting keeps what that change made it.
 */
internal suspend fun settleSplitOf(
    dao: BudgetRecordDao,
    part: BudgetRecordEntity,
) {
    val parentId = part.body()?.displayString(PARENT_ID_FIELD) ?: return
    val parent = dao.find(part.budgetId, part.recordType, parentId)?.takeIf { it.localJson == null } ?: return
    val hasParts = dao.findSplitChildren(part.budgetId, parentId).any { !it.localDeleted && !it.remoteDeleted }
    if (parent.isParent != hasParts) dao.put(parent.copy(isParent = hasParts))
}

/** Actual's id for a split's line, or the one its row has on this device until Actual gives it one. */
internal fun splitPartId(
    parentId: String,
    index: Int,
    line: JsonObject,
): String = line.displayString("id")?.takeIf(String::isNotBlank) ?: "$parentId:split:$index"

/** The record ids of a split's parts, or null when this isn't a split. */
fun SearchableBudgetTransaction.splitPartIds(): List<String>? {
    val lines = splitJson?.let(::parseSubtransactions).orEmpty()
    return if (isParent) lines.mapIndexed { index, line -> splitPartId(recordId, index, line) } else null
}
