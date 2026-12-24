package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.BudgetSyncStateEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

fun LocalBudgetRepository.observeRecords(
    budgetId: String,
    recordType: String,
): Flow<List<BudgetRecordEntity>> = database.budgetRecordDao().observeVisible(budgetId, recordType).stabilized()

fun LocalBudgetRepository.observeSearchableTransactions(budgetId: String): Flow<List<SearchableBudgetTransaction>> =
    database.budgetRecordDao().observeSearchableTransactions(budgetId).stabilizedWithoutHistory { it.sharingValues() }

fun LocalBudgetRepository.observeRecordIds(
    budgetId: String,
    recordType: String,
): Flow<List<String>> = database.budgetRecordDao().observeVisibleRecordIds(budgetId, recordType).stabilized()

fun LocalBudgetRepository.observeRecord(
    budgetId: String,
    recordType: String,
    recordId: String,
): Flow<BudgetRecordEntity?> = database.budgetRecordDao().observeVisibleRecord(budgetId, recordType, recordId).stabilized()

fun LocalBudgetRepository.observeRecentRecords(
    budgetId: String,
    recordType: String,
    limit: Int,
): Flow<List<BudgetRecordEntity>> = database.budgetRecordDao().observeRecentVisible(budgetId, recordType, limit).stabilized()

/** How many uncategorized transactions the screens read at most; [observeUncategorizedCount] says how many there are. */
const val UNCATEGORIZED_WINDOW = 200

fun LocalBudgetRepository.observeUncategorizedTransactions(
    budgetId: String,
    limit: Int = UNCATEGORIZED_WINDOW,
): Flow<List<BudgetRecordEntity>> = database.budgetRecordDao().observeUncategorizedTransactions(budgetId, limit).stabilized()

suspend fun LocalBudgetRepository.findUncategorizedTransactions(
    budgetId: String,
    limit: Int = UNCATEGORIZED_WINDOW,
): List<BudgetRecordEntity> = database.budgetRecordDao().observeUncategorizedTransactions(budgetId, limit).first()

fun LocalBudgetRepository.observeUncategorizedCount(budgetId: String): Flow<Long> =
    database.budgetRecordDao().observeUncategorizedCount(budgetId).stabilized()

suspend fun LocalBudgetRepository.countUncategorized(budgetId: String): Long =
    database.budgetRecordDao().observeUncategorizedCount(budgetId).first()

fun LocalBudgetRepository.observeRecentTransactionsForAccount(
    budgetId: String,
    accountId: String,
    limit: Int,
    offset: Int = 0,
): Flow<List<BudgetRecordEntity>> {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(accountId, "accountId")
    require(limit in 1..MAX_RECENT_RECORDS) { "limit must be between 1 and $MAX_RECENT_RECORDS" }
    require(offset >= 0) { "offset must be non-negative" }
    return database.budgetRecordDao().observeRecentTransactionsForAccount(budgetId, accountId, limit, offset).stabilized()
}

fun LocalBudgetRepository.observeVisibleRecordCount(
    budgetId: String,
    recordType: String,
): Flow<Long> = database.budgetRecordDao().observeVisibleCount(budgetId, recordType).stabilized()

fun LocalBudgetRepository.observePendingWrites(budgetId: String): Flow<List<OutboxOperationEntity>> =
    database.outboxDao().observePending(budgetId)

fun LocalBudgetRepository.observeSyncState(budgetId: String): Flow<BudgetSyncStateEntity?> = database.budgetSyncStateDao().observe(budgetId)
