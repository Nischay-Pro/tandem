package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.coroutines.flow.Flow

private const val MAX_TRANSACTION_PAGE = 200
private const val MAX_CURSOR_DATE_LENGTH = 32
private const val RECORD_PAGE = 2_000

suspend fun LocalBudgetRepository.findRecords(
    budgetId: String,
    recordType: String,
    accountId: String? = null,
    categoryId: String? = null,
    payeeId: String? = null,
    fromDate: String? = null,
    throughDate: String? = null,
): List<BudgetRecordEntity> {
    val dao = database.budgetRecordDao()
    return when {
        accountId != null -> {
            dao.findVisibleForAccount(budgetId, recordType, accountId, categoryId, payeeId, fromDate, throughDate)
        }

        categoryId != null -> {
            dao.findVisibleForCategory(budgetId, recordType, categoryId, payeeId, fromDate, throughDate)
        }

        payeeId != null -> {
            dao.findVisibleForPayee(budgetId, recordType, payeeId, fromDate, throughDate)
        }

        fromDate != null || throughDate != null -> {
            dao.findVisibleFrom(budgetId, recordType, fromDate.orEmpty(), throughDate)
        }

        else -> {
            dao.findAllVisible(budgetId, recordType)
        }
    }
}

/** [action] on every visible [recordType] record of [budgetId] in the order [findRecords] lists them, reading a page at a time. */
suspend fun LocalBudgetRepository.forEachVisibleRecord(
    budgetId: String,
    recordType: String,
    pageSize: Int = RECORD_PAGE,
    action: (BudgetRecordEntity) -> Unit,
) {
    val dao = database.budgetRecordDao()
    var offset = 0
    do {
        val page = dao.findVisiblePage(budgetId, recordType, pageSize, offset)
        page.forEach(action)
        offset += page.size
    } while (page.size == pageSize)
}

suspend fun LocalBudgetRepository.findRecordsByIds(
    budgetId: String,
    recordType: String,
    recordIds: Collection<String>,
): List<BudgetRecordEntity> {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(recordType, "recordType")
    val ids = recordIds.distinct()
    ids.forEach { requireIdentifier(it, "recordId") }
    if (ids.isEmpty()) return emptyList()
    return ids.chunked(QUERY_ID_CHUNK).flatMap { chunk ->
        database.budgetRecordDao().findVisibleByIds(budgetId, recordType, chunk)
    }
}

suspend fun LocalBudgetRepository.findRecordIds(
    budgetId: String,
    recordType: String,
): List<String> {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(recordType, "recordType")
    return database.budgetRecordDao().findVisibleRecordIds(budgetId, recordType)
}

suspend fun LocalBudgetRepository.findRecentRecords(
    budgetId: String,
    recordType: String,
    limit: Int,
): List<BudgetRecordEntity> {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(recordType, "recordType")
    require(limit in 1..MAX_RECENT_RECORDS) { "limit must be between 1 and $MAX_RECENT_RECORDS" }
    return database.budgetRecordDao().findRecentVisible(budgetId, recordType, limit)
}

suspend fun LocalBudgetRepository.findTransactionPage(
    budgetId: String,
    cursorDate: String? = null,
    cursorId: String = "",
    limit: Int = 50,
    cursorSortOrder: Double = 0.0,
): List<BudgetRecordEntity> {
    requireIdentifier(budgetId, "budgetId")
    require(limit in 1..MAX_TRANSACTION_PAGE) { "limit must be between 1 and $MAX_TRANSACTION_PAGE" }
    if (cursorDate != null) require(cursorDate.length <= MAX_CURSOR_DATE_LENGTH) { "cursorDate is too long" }
    if (cursorId.isNotEmpty()) requireIdentifier(cursorId, "cursorId")
    val dao = database.budgetRecordDao()
    return when {
        cursorId.isEmpty() -> {
            dao.findRecentVisible(budgetId, "transaction", limit)
        }

        cursorDate == null -> {
            dao.findUndatedTransactionPage(budgetId, cursorId, limit)
        }

        else -> {
            val dated = dao.findDatedTransactionPage(budgetId, cursorDate, cursorSortOrder, cursorId, limit)
            if (dated.size < limit) dated + dao.findUndatedTransactionPage(budgetId, "", limit - dated.size) else dated
        }
    }
}

suspend fun LocalBudgetRepository.countVisibleRecords(
    budgetId: String,
    recordType: String,
): Long {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(recordType, "recordType")
    return database.budgetRecordDao().countVisible(budgetId, recordType)
}

suspend fun LocalBudgetRepository.findRecord(
    budgetId: String,
    recordType: String,
    recordId: String,
): BudgetRecordEntity? = database.budgetRecordDao().find(budgetId, recordType, recordId)

/** A record's row as stored, one deleted here or in Actual included. */
fun LocalBudgetRepository.observeStoredRecord(
    budgetId: String,
    recordType: String,
    recordId: String,
): Flow<BudgetRecordEntity?> = database.budgetRecordDao().observeStored(budgetId, recordType, recordId).stabilized()
