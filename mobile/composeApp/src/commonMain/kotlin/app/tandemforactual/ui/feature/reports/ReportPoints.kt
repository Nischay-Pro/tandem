package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.database.AccountDayAggregate
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.CategoryMonthAggregate
import app.tandemforactual.data.database.MonthlyIncomeSpendingAggregate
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
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.netWorthByMonth
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

internal fun categorySpendingPoints(
    aggregates: List<CategoryMonthAggregate>,
    categoryNames: Map<String, String>,
): List<CategorySpendingPoint> =
    aggregates
        .groupBy(CategoryMonthAggregate::categoryId)
        .map { (categoryId, monthlyValues) ->
            CategorySpendingPoint(
                categoryId,
                categoryNames[categoryId] ?: categoryId,
                monthlyValues.sumOf(CategoryMonthAggregate::spendingMinor).coerceAtLeast(0L),
            )
        }.sortedWith(compareByDescending<CategorySpendingPoint> { it.spendingMinor }.thenBy { it.category.lowercase() })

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
            (total?.spendingMinor ?: 0).coerceAtLeast(0L),
        )
    }
}

internal fun budgetedSpentPoints(
    budgetMonthRecords: List<BudgetRecordEntity>,
    spendingByCategoryMonth: List<CategoryMonthAggregate>,
    window: ReportWindow,
    categoryNames: Map<String, String>,
): List<BudgetedSpentPoint> {
    val selectedMonthIds = window.monthIds.toSet()
    val totals = BudgetedTotals(categoryNames)
    budgetMonthRecords
        .asSequence()
        .filter { window.covers(it.recordId, selectedMonthIds) && !it.localDeleted && !it.remoteDeleted }
        .mapNotNull { record -> record.recordBody()?.get(CATEGORY_GROUPS_FIELD) as? JsonArray }
        .flatMap { it.asSequence() }
        .mapNotNull { it as? JsonObject }
        .forEach(totals::add)
    val budgeted = totals.budgeted
    val excluded = totals.excluded
    val resolvedNames = totals.names
    excluded.removeAll(budgeted.keys)
    val spent =
        spendingByCategoryMonth
            .filter { window.covers(it.monthId, selectedMonthIds) && it.categoryId !in excluded }
            .groupBy(CategoryMonthAggregate::categoryId)
            .mapValues { (_, values) -> values.sumOf(CategoryMonthAggregate::spendingMinor).coerceAtLeast(0L) }
    return (budgeted.keys + spent.keys)
        .map { categoryId ->
            BudgetedSpentPoint(
                categoryId,
                resolvedNames[categoryId] ?: categoryId,
                budgeted[categoryId] ?: 0,
                spent[categoryId] ?: 0,
            )
        }.sortedWith(compareByDescending<BudgetedSpentPoint> { it.spentMinor }.thenBy { it.category.lowercase() })
}

private class BudgetedTotals(
    categoryNames: Map<String, String>,
) {
    val budgeted = mutableMapOf<String, Long>()
    val excluded = mutableSetOf<String>()
    val names = categoryNames.toMutableMap()

    fun add(group: JsonObject) {
        val groupExcluded = group.booleanValue(HIDDEN_FIELD) == true || group.isIncomeGroup()
        (group[CATEGORIES_FIELD] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.forEach { category ->
            addCategory(category, groupExcluded)
        }
    }

    private fun addCategory(
        category: JsonObject,
        groupExcluded: Boolean,
    ) {
        val categoryId = category.stringValue(ID_FIELD) ?: return
        if (groupExcluded || category.booleanValue(HIDDEN_FIELD) == true || category.booleanValue(DELETED_FIELD) == true) {
            excluded += categoryId
            return
        }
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

internal fun netWorthPoints(
    accountDays: List<AccountDayAggregate>,
    accounts: List<LiveAccountSummary>,
    monthIds: List<String>,
    todayIsoDate: String,
    converter: BudgetCurrencyConverter,
): List<NetWorthPoint> =
    netWorthByMonth(accountDays, accounts, monthIds, todayIsoDate, converter).mapNotNull { month ->
        val parsed = parseReportMonth(month.monthId) ?: return@mapNotNull null
        NetWorthPoint(month.monthId, formatMonth(parsed.year, parsed.month), month.assetsMinor, month.debtsMinor)
    }
