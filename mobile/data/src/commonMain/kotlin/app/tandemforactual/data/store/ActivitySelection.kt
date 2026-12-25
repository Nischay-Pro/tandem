package app.tandemforactual.data.store

import app.tandemforactual.data.database.ActivitySelectionRow

/** The amount, cleared and reconciled flags and notes of the listed transactions among [ids], without their JSON. */
suspend fun LocalBudgetRepository.findActivitySelection(
    budgetId: String,
    ids: Collection<String>,
): List<ActivitySelectionRow> {
    requireIdentifier(budgetId, "budgetId")
    val dao = database.budgetRecordDao()
    return ids.distinct().chunked(QUERY_ID_CHUNK).flatMap { dao.findSelectionRows(budgetId, it) }
}
