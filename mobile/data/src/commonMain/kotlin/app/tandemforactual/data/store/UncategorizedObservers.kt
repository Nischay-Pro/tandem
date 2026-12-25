package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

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
