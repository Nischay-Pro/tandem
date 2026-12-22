package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.actual.TANDEM_ID_PREFIX

/**
 * Gives changes an earlier version of Tandem queued under a `tandem:` id their transaction's own id, along with what
 * this device shows for them. [actualIds] names the transaction behind each of those ids.
 */
internal suspend fun LocalBudgetRepository.adoptTransactionIds(
    budgetId: String,
    actualIds: suspend (Set<String>) -> Map<String, String>,
) {
    val waiting = database.outboxDao().findTransactionIdsLike(budgetId, "$TANDEM_ID_PREFIX%")
    if (waiting.isEmpty()) return
    val ids = actualIds(waiting.toSet())
    database.withWriteTransaction {
        ids.forEach { (tandemId, actualId) -> adoptTransactionId(budgetId, tandemId, actualId) }
    }
}

/** A transaction this device already has under its own id keeps that record, with the queued change shown on top. */
private suspend fun LocalBudgetRepository.adoptTransactionId(
    budgetId: String,
    tandemId: String,
    actualId: String,
) {
    val outbox = database.outboxDao()
    val records = database.budgetRecordDao()
    outbox.renameTransaction(budgetId, tandemId, actualId)
    if (records.find(budgetId, TRANSACTION_RECORD_TYPE, actualId) == null) {
        records.renameTransaction(budgetId, tandemId, actualId)
        records.renameSplitParent(budgetId, tandemId, actualId)
    } else {
        records.clearLocalOverlay(budgetId, TRANSACTION_RECORD_TYPE, tandemId)
        outbox.findNewestUnresolvedForRecord(budgetId, TRANSACTION_RECORD_TYPE, actualId)?.let { reapplyNewestUnresolvedWrite(it) }
    }
}
