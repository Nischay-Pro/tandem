package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordDao

/** Drops the overlay of a split part that no waiting write explains, which an earlier version left behind after a commit. */
internal suspend fun BudgetRecordDao.repairStrandedPartOverlays(budgetId: String) {
    val stranded = findStrandedPartOverlays(budgetId)
    if (stranded.isNotEmpty()) putAll(stranded.map { it.restoredFromRemote() })
    findStrandedSyntheticParts(budgetId).forEach { deleteLocalOverlay(it.budgetId, it.recordType, it.recordId) }
}

/**
 * Shows again what was deleted on this device once that delete is no longer waiting, so that an undo, another device or
 * Actual bringing it back reaches the screen. What Actual deleted stays gone by its own mark.
 */
internal suspend fun BudgetRecordDao.showSettledDeletes(budgetId: String) {
    val settled = findSettledDeletes(budgetId)
    if (settled.isNotEmpty()) putAll(settled.map { it.restoredFromRemote() })
}

/**
 * Whether deleting [transactionId] is still waiting. A part hidden without that is alive in Actual, so a split editor has
 * to keep it: saving without it would delete it there.
 */
suspend fun LocalBudgetRepository.isWaitingDelete(
    budgetId: String,
    transactionId: String,
): Boolean =
    findRecord(budgetId, TRANSACTION_RECORD_TYPE, transactionId)?.localDeleted == true &&
        database.outboxDao().findNewestUnresolvedForRecord(budgetId, TRANSACTION_RECORD_TYPE, transactionId) != null
