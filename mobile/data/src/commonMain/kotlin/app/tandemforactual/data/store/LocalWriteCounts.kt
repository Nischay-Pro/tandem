package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity

/** How many writes of [budgetId] have [status]; the queue itself isn't read. */
suspend fun LocalBudgetRepository.countWrites(
    budgetId: String,
    status: String,
): Int = database.outboxDao().countByStatus(budgetId, status)

/** How many writes of the given kinds of [budgetId] have [status]. */
suspend fun LocalBudgetRepository.countWrites(
    budgetId: String,
    recordTypes: List<String>,
    status: String,
): Int = database.outboxDao().countByTypesAndStatus(budgetId, recordTypes, status)

/** The [limit] most recently changed writes of [recordType], newest first. */
suspend fun LocalBudgetRepository.newestWrites(
    budgetId: String,
    recordType: String,
    limit: Int,
): List<OutboxOperationEntity> {
    requireIdentifier(budgetId, "budgetId")
    return database.outboxDao().findNewest(budgetId, recordType, limit)
}

/** The transaction writes of [budgetId] whose outcome is unknown. */
internal suspend fun LocalBudgetRepository.uncertainTransactionWrites(budgetId: String): List<OutboxOperationEntity> =
    database.outboxDao().findByTypeAndStatus(budgetId, TRANSACTION_RECORD_TYPE, "uncertain")

/** Whether anything of [budgetId] still waits to reach Actual or needs a decision. */
suspend fun LocalBudgetRepository.hasUnsentWrites(budgetId: String): Boolean = database.outboxDao().hasUnsent(budgetId)

/** Runs [action] on every waiting write of [recordType], [PAGE] rows at a time. */
internal suspend fun LocalBudgetRepository.forEachPendingWrite(
    budgetId: String,
    recordType: String,
    action: suspend (OutboxOperationEntity) -> Unit,
) {
    var after = ""
    while (true) {
        val page = database.outboxDao().findPendingPage(budgetId, recordType, after, WRITE_PAGE)
        page.forEach { action(it) }
        after = page.lastOrNull()?.operationId ?: return
    }
}

private const val WRITE_PAGE = 500
