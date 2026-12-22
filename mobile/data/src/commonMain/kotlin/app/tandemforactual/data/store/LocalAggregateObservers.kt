package app.tandemforactual.data.store

import app.tandemforactual.data.actual.LAST_TEXT_DATE
import app.tandemforactual.data.database.AccountDayAggregate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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

/**
 * Each account's balance on this device across every date, counting unsent edits, as Actual's account list shows it: a
 * payment dated next week already comes off. Accounts without transactions are left out.
 */
fun LocalBudgetRepository.observeAccountBalances(budgetId: String): Flow<Map<String, Long>> =
    observeAccountDailyActivity(budgetId, LAST_TEXT_DATE).map { days ->
        days.groupBy { it.accountId }.mapValues { (_, accountDays) -> accountDays.sumOf { it.amountMinor } }
    }
