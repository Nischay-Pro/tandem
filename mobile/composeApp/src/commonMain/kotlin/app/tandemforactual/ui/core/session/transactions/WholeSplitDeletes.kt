package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.store.BulkTarget
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findRecordsByIds
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * The records to delete for [ids], each with how many of them it covers. Picking a split, or every part it has left with
 * at least one other row, deletes the split, and its parts are not deleted on their own.
 *
 * On purpose this isn't what Actual does with every part picked: it removes them one by one and keeps one uncategorized
 * transaction for the whole amount. Lists here show a split by its parts, so that would bring back money the person
 * just deleted. A last part deleted by itself does leave that transaction, as in Actual.
 */
internal suspend fun TransactionController.deletesFor(
    budgetId: String,
    ids: Set<String>,
): Map<String, Int> {
    val deletes = ids.associateWithTo(LinkedHashMap()) { 1 }
    val repository = host.repository
    if (ids.size < 2 || repository == null) return deletes
    val targets = readBulkSelection(budgetId, ids)?.targets.orEmpty()
    for ((split, parts) in targets.groupBy(BulkTarget::parent)) {
        if (split == null) continue
        val left = repository.partsLeft(budgetId, split)
        if (split.id in ids || (left.isNotEmpty() && ids.containsAll(left))) {
            parts.forEach { deletes.remove(it.id) }
            deletes[split.id] = parts.size + (deletes[split.id] ?: 0)
        }
    }
    return deletes
}

private suspend fun LocalBudgetRepository.partsLeft(
    budgetId: String,
    split: BulkTarget,
): List<String> {
    val listed = (split.body[SUBTRANSACTIONS_FIELD] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.stringValue(ID_FIELD) }
    return findRecordsByIds(budgetId, TRANSACTION_RECORD, listed).map { it.recordId }
}
