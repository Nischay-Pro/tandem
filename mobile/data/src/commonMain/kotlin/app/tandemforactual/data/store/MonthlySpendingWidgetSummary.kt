package app.tandemforactual.data.store

import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.firstFlowDate
import app.tandemforactual.data.counting.periodEnd
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.SpendingInsights

/** A category and what was spent in it this month, as a positive amount. */
data class SpendingCategory(
    val name: String,
    val spentMinor: Long,
)

/** What the monthly spending widget shows: this month's spending against last month's and where most of it went. */
data class MonthlySpendingWidgetSummary(
    val budgetName: String?,
    val spentMinor: Long?,
    val lastMonthSpentMinor: Long?,
    val topCategories: List<SpendingCategory>,
    val amountsHidden: Boolean,
    val displaySettings: BudgetDisplaySettings?,
    val locked: Boolean = false,
)

/** How many categories the widget names. */
const val MONTHLY_SPENDING_TOP_CATEGORIES = 3

/** The categories that took the most of [flows]' spending, biggest first, named from [names]; refunds beyond spending don't count. */
fun topSpendingCategories(
    flows: CountedFlows,
    names: Map<String, String>,
): List<SpendingCategory> =
    flows.spendingByCategory
        .filterValues { it > 0 }
        .mapNotNull { (id, spent) -> names[id]?.let { SpendingCategory(it, spent) } }
        .sortedByDescending { it.spentMinor }
        .take(MONTHLY_SPENDING_TOP_CATEGORIES)

/** How much more this month's spending is than last month's, negative when less, or null when there's nothing to compare. */
fun spendingChangeMinor(
    spentMinor: Long?,
    lastMonthMinor: Long?,
): Long? = if (spentMinor == null || lastMonthMinor == null || spentMinor == lastMonthMinor) null else spentMinor - lastMonthMinor

/**
 * Null when no budget is open. Spending is counted as the app counts it under [plan]: this month so far against the whole
 * of last month, each from where the budget's month starts; a month before the first transaction has nothing to show.
 * Amounts and names stay hidden while app lock, privacy mode or encryption protects the budget.
 */
suspend fun monthlySpendingWidgetSummary(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    plan: CountingPlan,
): MonthlySpendingWidgetSummary? {
    val budget = widgetBudget(preferences) ?: return null
    if (budget.amountsHidden) {
        return MonthlySpendingWidgetSummary(
            budget.name,
            null,
            null,
            emptyList(),
            amountsHidden = true,
            displaySettings = null,
            locked = budget.locked,
        )
    }
    val counting = storedCounting(repository, budget.id, plan)
    val first = counting.book.firstFlowDate()
    val monthId = plan.monthStart.monthOf(todayIso)
    val lastMonthId = SpendingInsights.shiftMonth(monthId, -1)
    val thisMonth = counting.flows(monthId, todayIso).takeIf { first != null && first <= todayIso }
    val lastMonth = counting.flows(lastMonthId, todayIso).takeIf { first != null && first <= periodEnd(lastMonthId, plan.monthStart) }
    return MonthlySpendingWidgetSummary(
        budget.name,
        thisMonth?.spendingMinor?.coerceAtLeast(0),
        lastMonth?.spendingMinor?.coerceAtLeast(0),
        thisMonth?.let { topSpendingCategories(it, counting.categoryNames) }.orEmpty(),
        amountsHidden = false,
        displaySettings = repository.readBudgetDisplaySettings(budget.id),
    )
}
