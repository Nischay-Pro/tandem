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
 * The records to delete for [ids], each with how many of them it covers. Picking every part a split has left deletes the
 * split, as picking the split does in Actual; one part on its own leaves the rest of its split.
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
        val left = split?.let { repository.partsLeft(budgetId, it) }.orEmpty()
        if (split != null && left.isNotEmpty() && ids.containsAll(left)) {
            parts.forEach { deletes.remove(it.id) }
            deletes[split.id] = parts.size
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
