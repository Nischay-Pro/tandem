package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.observeAccountDailyActivity
import app.tandemforactual.data.store.observeCategoryMonthAggregates
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.state.LiveAccountSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal class ReportsViewModels(
    repository: LocalBudgetRepository,
) {
    val budgetedAndSpent = BudgetedAndSpentReportViewModel(repository)
    val netWorth = NetWorthReportViewModel(repository)
}

internal class BudgetedAndSpentReportViewModel(
    private val repository: LocalBudgetRepository,
) {
    fun observe(
        budgetId: String,
        window: ReportWindow,
        categoryNames: Map<String, String>,
    ): Flow<List<BudgetedSpentPoint>> =
        combine(
            repository.observeRecords(budgetId, BUDGET_MONTH_RECORD),
            repository.observeCategoryMonthAggregates(budgetId, window.startDate, window.throughDate),
        ) { monthRecords, categoryMonthAmounts ->
            budgetedSpentPoints(monthRecords, categoryMonthAmounts, window, categoryNames)
        }.flowOn(Dispatchers.Default)
}

internal class NetWorthReportViewModel(
    private val repository: LocalBudgetRepository,
) {
    fun observe(
        budgetId: String,
        monthIds: List<String>,
        todayIsoDate: String,
        accounts: List<LiveAccountSummary>,
        converter: BudgetCurrencyConverter,
    ): Flow<List<NetWorthPoint>> =
        repository
            .observeAccountDailyActivity(budgetId, todayIsoDate)
            .map { netWorthPoints(it, accounts, monthIds, todayIsoDate, converter) }
            .flowOn(Dispatchers.Default)
}
