package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** A tracking budget's month: income expected and received, spending budgeted and spent, and what was saved against the plan. */
internal data class TrackingMonthFigures(
    val expectedIncomeMinor: Long,
    val receivedIncomeMinor: Long,
    val budgetedMinor: Long,
    val spentMinor: Long,
    val overspentCategories: Int,
    val overspentMinor: Long,
) {
    val plannedSavingsMinor: Long get() = expectedIncomeMinor - budgetedMinor
    val savedMinor: Long get() = receivedIncomeMinor - spentMinor
    val savedAgainstPlanMinor: Long get() = savedMinor - plannedSavingsMinor
}

/**
 * Actual's tracking summary for [groups], the month's shown groups. Received income, budgeted and spent are the sheet's
 * own `total-income`, `total-budget-income`, `total-budgeted` and `total-spent` from [month] when it has them, which leave
 * out hidden categories and hidden expense groups but always count the income group, so expected income counts even when
 * that group is hidden. Overspending counts the shown expense categories.
 */
internal fun trackingMonthFigures(
    groups: List<LiveCategoryGroupSummary>,
    month: LiveBudgetMonthSummary?,
): TrackingMonthFigures {
    val income = groups.filter { it.isIncome }
    val expenses = groups.filterNot { it.isIncome }.flatMap { it.categories }
    val overspent = expenses.filter { it.balanceMinor < 0 }
    return TrackingMonthFigures(
        expectedIncomeMinor = month?.totalBudgetIncomeMinor ?: income.sumOf { it.assignedMinor },
        receivedIncomeMinor = month?.totalIncomeMinor ?: income.sumOf { it.activityMinor },
        budgetedMinor = month?.totalBudgetedMinor ?: expenses.sumOf { it.assignedMinor },
        spentMinor = -(month?.totalSpentMinor ?: expenses.sumOf { it.activityMinor }),
        overspentCategories = overspent.size,
        overspentMinor = -overspent.sumOf { it.balanceMinor },
    )
}

/**
 * The sheet's `total-budget-income`: what the income group's shown categories are budgeted, with pending changes to
 * them, whether the group itself is hidden or not.
 */
internal fun budgetIncomeMinor(
    month: JsonObject,
    budgets: Map<String, Long>,
    visibility: Map<String, Boolean>,
): Long? {
    val groups = (month[CATEGORY_GROUPS_FIELD] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    val group = groups.firstOrNull { it.isIncomeGroup() == true }
    val budgeted = group?.longValue(BUDGETED_FIELD) ?: return null
    val categories = (group[CATEGORIES_FIELD] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    return budgeted +
        categories.sumOf { category ->
            val pending =
                category.stringValue(ID_FIELD)?.let { id -> budgets[id]?.takeUnless { category.isHiddenCategory(visibility[id]) } }
            pending?.minus(category.assignedMinor()) ?: 0L
        }
}

/** Whether the open budget is a tracking budget, where categories get a plan instead of money. */
internal val AppState.isTrackingBudget: Boolean
    get() = selectedBudgetId.isNotBlank() && budgetDisplaySettings?.budgetType == TRACKING_BUDGET_TYPE
