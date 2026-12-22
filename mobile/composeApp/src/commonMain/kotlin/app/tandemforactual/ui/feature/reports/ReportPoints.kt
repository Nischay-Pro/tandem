package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.counting.PendingCategoryDeletes
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.ASSIGNED_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.DELETED_FIELD
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.IS_INCOME_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.netWorthByMonth
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

internal fun monthlyMoneyPoints(
    aggregates: List<MonthlyIncomeSpendingAggregate>,
    window: ReportWindow,
): List<MonthlyMoneyPoint> {
    val totals = aggregates.associateBy(MonthlyIncomeSpendingAggregate::monthId)
    val monthIds =
        if (window.allDates) {
            val firstMonthId = totals.keys.minOrNull() ?: return emptyList()
            reportMonthsBetween(firstMonthId, window.endMonthId)
        } else {
            window.monthIds
        }
    return monthIds.map { monthId ->
        val month = parseReportMonth(monthId)
        val total = totals[monthId]
        MonthlyMoneyPoint(
            monthId,
            month?.let { formatMonth(it.year, it.month) } ?: monthId,
            total?.incomeMinor ?: 0,
            total?.spendingMinor ?: 0L,
        )
    }
}

/**
 * Each category's assigned and net spent over [window]. Spent is the counting module's [spending] for the window, and
 * assigned follows the same rules: income and deleted categories never count, hidden ones only when [countHidden].
 * Budgets the queued category [deletes] move count in their transfer categories.
 */
internal fun budgetedSpentPoints(
    budgetMonthRecords: List<BudgetRecordEntity>,
    spending: Map<String, Long>,
    window: ReportWindow,
    categoryNames: Map<String, String>,
    countHidden: Boolean,
    deletes: PendingCategoryDeletes = PendingCategoryDeletes(),
): List<BudgetedSpentPoint> {
    val selectedMonthIds = window.monthIds.toSet()
    val totals = BudgetedTotals(categoryNames, countHidden)
    budgetMonthRecords
        .asSequence()
        .filter { window.covers(it.recordId, selectedMonthIds) && !it.localDeleted && !it.remoteDeleted }
        .mapNotNull { record -> record.recordBody()?.let(deletes::month)?.get(CATEGORY_GROUPS_FIELD) as? JsonArray }
        .flatMap { it.asSequence() }
        .mapNotNull { it as? JsonObject }
        .forEach(totals::add)
    val budgeted = totals.budgeted
    return (budgeted.keys + spending.keys)
        .map { categoryId ->
            BudgetedSpentPoint(
                categoryId,
                totals.names[categoryId] ?: categoryId,
                budgeted[categoryId] ?: 0,
                spending[categoryId] ?: 0,
            )
        }.sortedWith(compareByDescending<BudgetedSpentPoint> { it.spentMinor }.thenBy { it.category.lowercase() })
}

private class BudgetedTotals(
    categoryNames: Map<String, String>,
    private val countHidden: Boolean,
) {
    val budgeted = mutableMapOf<String, Long>()
    val names = categoryNames.toMutableMap()

    fun add(group: JsonObject) {
        val groupLeftOut = (!countHidden && group.booleanValue(HIDDEN_FIELD) == true) || group.isIncomeGroup()
        (group[CATEGORIES_FIELD] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.forEach { category ->
            addCategory(category, groupLeftOut)
        }
    }

    private fun addCategory(
        category: JsonObject,
        groupLeftOut: Boolean,
    ) {
        val categoryId = category.stringValue(ID_FIELD) ?: return
        val hiddenLeftOut = !countHidden && category.booleanValue(HIDDEN_FIELD) == true
        if (groupLeftOut || hiddenLeftOut || category.booleanValue(DELETED_FIELD) == true) return
        val assigned = category.longValue(BUDGETED_FIELD) ?: category.longValue(ASSIGNED_FIELD) ?: 0L
        budgeted[categoryId] = (budgeted[categoryId] ?: 0L) + assigned
        category.stringValue(NAME_FIELD)?.let { names[categoryId] = it }
    }
}

private fun ReportWindow.covers(
    monthId: String,
    selectedMonthIds: Set<String>,
): Boolean = if (allDates) monthId <= endMonthId else monthId in selectedMonthIds

private fun JsonObject.isIncomeGroup(): Boolean = booleanValue(IS_INCOME_COLUMN) ?: booleanValue(IS_INCOME_FIELD) ?: false

/** Each month's closing net worth in [monthIds], as the counting module counts it. */
internal fun AppCounting.netWorthPoints(
    monthIds: List<String>,
    today: String,
): List<NetWorthPoint> =
    netWorthByMonth(monthIds, today).mapNotNull { month ->
        val parsed = parseReportMonth(month.monthId) ?: return@mapNotNull null
        NetWorthPoint(month.monthId, formatMonth(parsed.year, parsed.month), month.assetsMinor, month.debtsMinor, month.missingRates)
    }
