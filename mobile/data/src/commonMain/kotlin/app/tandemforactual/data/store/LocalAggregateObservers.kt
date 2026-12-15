package app.tandemforactual.data.store

import app.tandemforactual.data.database.AccountDayAggregate
import app.tandemforactual.data.database.CategoryMonthAggregate
import app.tandemforactual.data.database.MonthlyIncomeSpendingAggregate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun LocalBudgetRepository.observeCategoryMonthAggregates(
    budgetId: String,
    fromDate: String?,
    throughDate: String?,
): Flow<List<CategoryMonthAggregate>> =
    database.budgetRecordDao().observeCategoryMonthAggregates(budgetId, fromDate, throughDate).stabilized()

fun LocalBudgetRepository.observeMonthlyIncomeAndSpending(
    budgetId: String,
    fromDate: String?,
    throughDate: String?,
): Flow<List<MonthlyIncomeSpendingAggregate>> =
    database.budgetRecordDao().observeMonthlyIncomeAndSpending(budgetId, fromDate, throughDate).stabilized()

fun LocalBudgetRepository.observeAccountDailyActivity(
    budgetId: String,
    throughDate: String,
): Flow<List<AccountDayAggregate>> = database.budgetRecordDao().observeAccountDailyActivity(budgetId, throughDate).stabilized()

fun LocalBudgetRepository.observeClearedAccountBalance(
    budgetId: String,
    accountId: String,
): Flow<Long> = database.budgetRecordDao().observeClearedAccountBalance(budgetId, accountId).stabilized()

/** The account's balance through [throughDate] on this device, counting edits still waiting to sync. */
fun LocalBudgetRepository.observeAccountBalanceThrough(
    budgetId: String,
    accountId: String,
    throughDate: String,
): Flow<Long> =
    observeAccountDailyActivity(budgetId, throughDate).map { days ->
        days.filter { it.accountId == accountId }.sumOf { it.amountMinor }
    }

/** Each account's balance through [throughDate] on this device, counting unsent edits; accounts without transactions are left out. */
fun LocalBudgetRepository.observeAccountBalances(
    budgetId: String,
    throughDate: String,
): Flow<Map<String, Long>> =
    observeAccountDailyActivity(budgetId, throughDate).map { days ->
        days.groupBy { it.accountId }.mapValues { (_, accountDays) -> accountDays.sumOf { it.amountMinor } }
    }
