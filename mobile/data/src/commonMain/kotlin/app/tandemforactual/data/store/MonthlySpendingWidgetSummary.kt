package app.tandemforactual.data.store

import app.tandemforactual.data.planning.SpendingInsights
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** A category and what was spent in it this month, as a positive amount. */
data class SpendingCategory(
    val name: String,
    val spentMinor: Long,
)

/** What the monthly spending widget shows: this month's spending against last month's and where most of it went. */
data class MonthlySpendingWidgetSummary(
    val budgetName: String,
    val spentMinor: Long?,
    val lastMonthSpentMinor: Long?,
    val topCategories: List<SpendingCategory>,
    val amountsHidden: Boolean,
    val displaySettings: BudgetDisplaySettings?,
    val locked: Boolean = false,
)

/** How many categories the widget names. */
const val MONTHLY_SPENDING_TOP_CATEGORIES = 3

/** The categories that took the most spending in one Actual budget month, biggest first; refunds beyond spending don't count. */
fun topSpendingCategories(budgetMonthJson: String): List<SpendingCategory> {
    val month = runCatching { Json.parseToJsonElement(budgetMonthJson) as? JsonObject }.getOrNull() ?: return emptyList()
    return (month["categoryGroups"] as? JsonArray)
        .orEmpty()
        .mapNotNull { it as? JsonObject }
        .flatMap { (it["categories"] as? JsonArray).orEmpty() }
        .mapNotNull { category ->
            val body = category as? JsonObject ?: return@mapNotNull null
            val name = (body["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val spent = -((body["spent"] as? JsonPrimitive)?.longOrNull ?: 0L)
            SpendingCategory(name, spent).takeIf { spent > 0 }
        }.sortedByDescending { it.spentMinor }
        .take(MONTHLY_SPENDING_TOP_CATEGORIES)
}

/** "$90.00 less than last month", or just "Spent this month" when there's nothing to compare with. */
fun spendingComparisonText(
    spentMinor: Long?,
    lastMonthMinor: Long?,
    format: (Long) -> String,
): String {
    if (spentMinor == null || lastMonthMinor == null || spentMinor == lastMonthMinor) return "Spent this month"
    val difference = format(kotlin.math.abs(spentMinor - lastMonthMinor))
    return if (spentMinor > lastMonthMinor) "$difference more than last month" else "$difference less than last month"
}

/** Null when no budget is open; amounts and names stay hidden while app lock, privacy mode or encryption protects the budget. */
suspend fun monthlySpendingWidgetSummary(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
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
    val monthId = todayIso.take(7)

    suspend fun monthJson(id: String) = repository.findRecord(budget.id, "budget-month", id)?.let { it.localJson ?: it.remoteJson }
    val thisMonth = monthJson(monthId)
    val lastMonth = monthJson(SpendingInsights.shiftMonth(monthId, -1))
    return MonthlySpendingWidgetSummary(
        budget.name,
        thisMonth?.let { budgetMonthTotals(it).second },
        lastMonth?.let { budgetMonthTotals(it).second },
        thisMonth?.let(::topSpendingCategories).orEmpty(),
        amountsHidden = false,
        displaySettings = repository.readBudgetDisplaySettings(budget.id),
    )
}
