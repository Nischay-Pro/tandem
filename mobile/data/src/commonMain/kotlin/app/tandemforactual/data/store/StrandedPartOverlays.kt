package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordDao

/** Drops the overlay of a split part that no waiting write explains, which an earlier version left behind after a commit. */
internal suspend fun BudgetRecordDao.repairStrandedPartOverlays(budgetId: String) {
    val stranded = findStrandedPartOverlays(budgetId)
    if (stranded.isNotEmpty()) putAll(stranded.map { it.restoredFromRemote() })
    findStrandedSyntheticParts(budgetId).forEach { deleteLocalOverlay(it.budgetId, it.recordType, it.recordId) }
}
