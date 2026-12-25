package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.state.AppCounting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

internal class ReportsViewModels(
    repository: LocalBudgetRepository,
) {
    val budgetedAndSpent = BudgetedAndSpentReportViewModel(repository)
}

internal class BudgetedAndSpentReportViewModel(
    private val repository: LocalBudgetRepository,
) {
    /**
     * Assigned from the budget's months with the [waiting] edits and spent as [counting] counts it over [window]'s days
     * up to [today].
     */
    fun observe(
        budgetId: String,
        window: ReportWindow,
        categoryNames: Map<String, String>,
        counting: Flow<AppCounting>,
        waiting: WaitingEdits,
        today: String,
    ): Flow<List<BudgetedSpentPoint>> =
        combine(repository.observeRecords(budgetId, BUDGET_MONTH_RECORD), counting) { monthRecords, counted ->
            val spending = counted.flows(reportCountingWindow(window, counted.monthStart, today)).spendingByCategory
            budgetedSpentPoints(
                monthRecords,
                spending,
                window,
                categoryNames,
                counted.options.hiddenCategoriesInSpending,
                waiting,
            )
        }.flowOn(Dispatchers.Default)
}
