package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.state.AppCounting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal class ReportsViewModels(
    repository: LocalBudgetRepository,
) {
    val budgetedAndSpent = BudgetedAndSpentReportViewModel(repository)
}

internal class BudgetedAndSpentReportViewModel(
    private val repository: LocalBudgetRepository,
) {
    /** Assigned from the budget's months and spent as [counting] counts it over [window]'s days up to [today]. */
    fun observe(
        budgetId: String,
        window: ReportWindow,
        categoryNames: Map<String, String>,
        counting: AppCounting,
        today: String,
    ): Flow<List<BudgetedSpentPoint>> =
        repository
            .observeRecords(budgetId, BUDGET_MONTH_RECORD)
            .map { monthRecords ->
                val spending = counting.flows(reportCountingWindow(window, counting.monthStart, today)).spendingByCategory
                budgetedSpentPoints(
                    monthRecords,
                    spending,
                    window,
                    categoryNames,
                    counting.options.hiddenCategoriesInSpending,
                    counting.deletes,
                )
            }.flowOn(Dispatchers.Default)
}
