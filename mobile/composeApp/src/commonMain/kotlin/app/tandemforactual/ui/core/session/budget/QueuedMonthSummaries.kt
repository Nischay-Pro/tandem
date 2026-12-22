package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.liveBudgetMonthSummary
import app.tandemforactual.ui.core.state.monthWalkStart

/**
 * [record]'s summary with every edit of [budgetId] still waiting on this device, as the budget screen shows it. [history]
 * holds the budget's month records, which the walk reads only when a queued edit reaches the month from an earlier one.
 */
internal fun BudgetEditQueue.queuedMonthSummary(
    budgetId: String,
    record: BudgetRecordEntity?,
    categories: List<BudgetRecordEntity>,
    groups: List<BudgetRecordEntity>,
    history: List<BudgetRecordEntity>,
): LiveBudgetMonthSummary? =
    liveBudgetMonthSummary(
        record,
        categories,
        groups,
        categoryVisibilityOverridesFor(budgetId),
        categoryGroupNameOverridesFor(budgetId),
        categoryNameOverridesFor(budgetId),
        categoryGroupIdOverridesFor(budgetId),
        categoryGroupVisibilityOverridesFor(budgetId),
        deletedCategoryIdsFor(budgetId),
        pendingCategoryGroupCreatesFor(budgetId),
        pendingCategoryCreatesFor(budgetId),
        record?.let { pendingCategoryBudgetOverrides(budgetId, it.recordId) }.orEmpty(),
        record?.let { pendingCategoryCarryoverOverrides(budgetId, it.recordId) }.orEmpty(),
        pendingBudgetMutationsFor(budgetId),
        history,
    )

/** [budgetId]'s month records when a queued edit reaches one of [monthIds] from an earlier month, else none, read once. */
internal suspend fun BudgetEditQueue.queuedMonthHistory(
    repository: LocalBudgetRepository,
    budgetId: String,
    monthIds: List<String>,
): List<BudgetRecordEntity> {
    val pending = pendingBudgetMutationsFor(budgetId)
    return if (monthIds.any { monthWalkStart(pending, it) != null }) repository.findRecords(budgetId, BUDGET_MONTH_RECORD) else emptyList()
}
