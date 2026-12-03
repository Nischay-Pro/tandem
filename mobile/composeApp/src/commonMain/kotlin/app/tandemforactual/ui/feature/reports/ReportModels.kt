package app.tandemforactual.ui.feature.reports
import app.tandemforactual.data.database.AccountDayAggregate
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.CategoryMonthAggregate
import app.tandemforactual.data.database.MonthlyIncomeSpendingAggregate
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.ReportMonth
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.formatReportPercentage
import app.tandemforactual.ui.core.format.formatShortMonth
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

internal data class CategorySpendingPoint(
    val categoryId: String,
    val category: String,
    val spendingMinor: Long,
)

internal const val OTHER_CATEGORY_CHART_ID = "__tandem_report_other__"

internal fun categoryChartPoints(categories: List<CategorySpendingPoint>): List<CategorySpendingPoint> {
    val spending = categories.filter { it.spendingMinor > 0L }
    if (spending.size <= 1) return spending
    val total = spending.sumOf(CategorySpendingPoint::spendingMinor)
    val visible =
        spending
            .filter { it.spendingMinor.toDouble() / total.toDouble() >= 0.04 }
            .take(7)
            .ifEmpty { spending.take(7) }
    val visibleIds = visible.mapTo(mutableSetOf(), CategorySpendingPoint::categoryId)
    val otherAmount =
        spending
            .asSequence()
            .filterNot { it.categoryId in visibleIds }
            .sumOf(CategorySpendingPoint::spendingMinor)
    return if (otherAmount > 0L) {
        visible + CategorySpendingPoint(OTHER_CATEGORY_CHART_ID, "Other", otherAmount)
    } else {
        visible
    }
}

internal fun categoryCardRows(
    categories: List<CategorySpendingPoint>,
    limit: Int = 5,
): List<CategorySpendingPoint> {
    if (categories.size <= limit + 1) return categories
    val otherAmount = categories.drop(limit).sumOf { it.spendingMinor.coerceAtLeast(0L) }
    return categories.take(limit) + CategorySpendingPoint(OTHER_CATEGORY_CHART_ID, "Other", otherAmount)
}

internal data class MonthlyMoneyPoint(
    val monthId: String,
    val month: String,
    val incomeMinor: Long,
    val spendingMinor: Long,
) {
    val netMinor: Long get() = incomeMinor - spendingMinor
}

internal data class MonthlySpendingAverage(
    val averageMinor: Long,
    val monthCount: Int,
    val isCurrentMonthSoFar: Boolean,
)

internal fun monthlySpendingAverage(
    points: List<MonthlyMoneyPoint>,
    currentMonthId: String = platformTodayIsoDate().take(7),
): MonthlySpendingAverage? {
    val withData = points.dropWhile { it.incomeMinor == 0L && it.spendingMinor == 0L }
    val complete = withData.filter { it.monthId < currentMonthId }
    val counted = complete.ifEmpty { withData.filter { it.monthId == currentMonthId } }
    if (counted.isEmpty()) return null
    return MonthlySpendingAverage(counted.sumOf(MonthlyMoneyPoint::spendingMinor) / counted.size, counted.size, complete.isEmpty())
}

internal data class BudgetedSpentPoint(
    val categoryId: String,
    val category: String,
    val budgetedMinor: Long,
    val spentMinor: Long,
) {
    val isOverBudget: Boolean get() = spentMinor > budgetedMinor
}

internal fun categoryPercentage(
    amount: Long,
    total: Long,
): String = formatReportPercentage(if (total <= 0L || amount <= 0L) 0.0 else amount.toDouble() / total.toDouble())

internal fun createReportWindow(
    endMonthId: String,
    mode: ReportPeriodMode,
    rangeMonths: Int,
): ReportWindow? {
    val end = parseReportMonth(endMonthId) ?: return null
    val count = if (mode == ReportPeriodMode.MONTH) 1 else rangeMonths.coerceIn(3, 36)
    val months = (count - 1 downTo 0).map { offset -> reportMonthId(shiftReportMonth(end, -offset)) }
    val start = parseReportMonth(months.first()) ?: return null
    val firstDate = "${months.first()}-01"
    val lastDay = reportDaysInMonth(end.year, end.month)
    val throughDate = "${months.last()}-${lastDay.toString().padStart(2, '0')}"
    return ReportWindow(firstDate, throughDate, reportMonthId(start), reportMonthId(end), months)
}

internal fun createReportWindow(
    endMonthId: String,
    mode: ReportPeriodMode,
    rangePreset: ReportRangePreset,
    todayIsoDate: String,
    availableMonthIds: List<String> = emptyList(),
): ReportWindow? {
    if (mode == ReportPeriodMode.MONTH) return createReportWindow(endMonthId, mode, 1)
    rangePreset.monthCount?.let { count -> return createReportWindow(endMonthId, ReportPeriodMode.RANGE, count) }
    return when (rangePreset) {
        ReportRangePreset.YEAR_TO_DATE -> createYearToDateWindow(todayIsoDate)
        ReportRangePreset.LAST_YEAR -> createLastYearWindow(todayIsoDate)
        else -> createReportHistoryWindow(availableMonthIds, todayIsoDate)
    }
}

private fun createYearToDateWindow(todayIsoDate: String): ReportWindow? {
    val today = todayIsoDate.takeIf { it.length >= 10 } ?: return null
    val todayMonthId = today.take(7)
    val year = parseReportMonth(todayMonthId)?.year ?: return null
    val startMonthId = "${year.toString().padStart(4, '0')}-01"
    return ReportWindow("$startMonthId-01", today, startMonthId, todayMonthId, reportMonthsBetween(startMonthId, todayMonthId))
}

private fun createLastYearWindow(todayIsoDate: String): ReportWindow? {
    val year = parseReportMonth(todayIsoDate.take(7))?.year?.minus(1) ?: return null
    val paddedYear = year.toString().padStart(4, '0')
    return createReportWindow("$paddedYear-12", ReportPeriodMode.RANGE, 12)
}

/** The months the net worth report covers: the chosen run of months up to this one, or the budget's whole history. */
internal fun netWorthReportWindow(
    rangePreset: ReportRangePreset,
    todayIsoDate: String,
    availableMonthIds: List<String>,
): ReportWindow? =
    rangePreset.monthCount?.let { count -> createReportWindow(todayIsoDate.take(7), ReportPeriodMode.RANGE, count) }
        ?: createReportHistoryWindow(availableMonthIds, todayIsoDate)

internal fun createReportHistoryWindow(
    availableMonthIds: List<String>,
    todayIsoDate: String,
): ReportWindow? {
    val today = todayIsoDate.takeIf { it.length >= 10 } ?: return null
    val todayMonthId = today.take(7)
    if (parseReportMonth(todayMonthId) == null) return null
    val startMonthId =
        availableMonthIds
            .filter { parseReportMonth(it) != null && it <= todayMonthId }
            .minOrNull()
            ?.takeIf { it <= todayMonthId } ?: todayMonthId
    return ReportWindow(
        startDate = "$startMonthId-01",
        throughDate = today,
        startMonthId = startMonthId,
        endMonthId = todayMonthId,
        monthIds = reportMonthsBetween(startMonthId, todayMonthId),
        allDates = true,
    )
}

private fun reportMonthsBetween(
    startMonthId: String,
    endMonthId: String,
): List<String> {
    val start = parseReportMonth(startMonthId) ?: return emptyList()
    val end = parseReportMonth(endMonthId) ?: return emptyList()
    if (start.year * 12 + start.month > end.year * 12 + end.month) return emptyList()
    val result = mutableListOf<String>()
    var current = start
    while (current.year < end.year || (current.year == end.year && current.month <= end.month)) {
        result += reportMonthId(current)
        current = shiftReportMonth(current, 1)
    }
    return result
}

internal fun shiftReportMonthId(
    monthId: String,
    offset: Int,
): String? = parseReportMonth(monthId)?.let { reportMonthId(shiftReportMonth(it, offset)) }

/** A window covering just [monthId], for opening one month's transactions from a chart. */
internal fun reportMonthWindow(monthId: String): ReportWindow? =
    parseReportMonth(monthId)?.let { month ->
        val lastDay = reportDaysInMonth(month.year, month.month).toString().padStart(2, '0')
        ReportWindow("$monthId-01", "$monthId-$lastDay", monthId, monthId, listOf(monthId))
    }

internal fun reportMonthRangeLabel(
    startMonthId: String,
    endMonthId: String,
): String = "${reportMonthLabelShort(startMonthId)} – ${reportMonthLabelShort(endMonthId)}"

internal fun reportMonthLabelShort(monthId: String): String =
    parseReportMonth(monthId)?.let { formatShortMonth(it.year, it.month) } ?: monthId

/** A month's axis label, with a short year (Jan ’26) when [withYear] or in January so long ranges stay readable. */
internal fun reportMonthAxisLabel(
    monthId: String,
    withYear: Boolean = false,
): String =
    parseReportMonth(monthId)?.let {
        val name = formatShortMonthName(it.month)
        if (withYear || it.month == 1) "$name ’${(it.year % 100).toString().padStart(2, '0')}" else name
    } ?: monthId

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
    val budgeted = mutableMapOf<String, Long>()
    val excluded = mutableSetOf<String>()
    val resolvedNames = categoryNames.toMutableMap()
    budgetMonthRecords
        .asSequence()
        .filter { window.covers(it.recordId, selectedMonthIds) && !it.localDeleted && !it.remoteDeleted }
        .mapNotNull { record -> record.recordBody()?.get("categoryGroups") as? JsonArray }
        .flatMap { it.asSequence() }
        .mapNotNull { it as? JsonObject }
        .forEach { group ->
            val groupExcluded = group.booleanValue("hidden") == true || group.isIncomeGroup()
            (group["categories"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.forEach { category ->
                val categoryId = category.stringValue("id") ?: return@forEach
                if (groupExcluded || category.booleanValue("hidden") == true || category.booleanValue("deleted") == true) {
                    excluded += categoryId
                    return@forEach
                }
                val assigned = category.longValue("budgeted") ?: category.longValue("assigned") ?: 0L
                budgeted[categoryId] = (budgeted[categoryId] ?: 0L) + assigned
                category.stringValue("name")?.let { resolvedNames[categoryId] = it }
            }
        }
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

private fun ReportWindow.covers(
    monthId: String,
    selectedMonthIds: Set<String>,
): Boolean = if (allDates) monthId <= endMonthId else monthId in selectedMonthIds

private fun JsonObject.isIncomeGroup(): Boolean = booleanValue("is_income") ?: booleanValue("isIncome") ?: false

internal fun netWorthPoints(
    accountDays: List<AccountDayAggregate>,
    accounts: List<LiveAccountSummary>,
    monthIds: List<String>,
    todayIsoDate: String,
    converter: BudgetCurrencyConverter,
): List<NetWorthPoint> {
    val todayMonthId = todayIsoDate.take(7)
    val targetMonths = monthIds.filter { it <= todayMonthId }.sortedDescending()
    if (targetMonths.isEmpty()) return emptyList()

    val balances =
        accounts
            .mapNotNull { account -> account.balanceMinor?.let { account.id to it } }
            .toMap(mutableMapOf())
    if (balances.isEmpty()) return emptyList()
    val activityByDate = accountDays.groupBy(AccountDayAggregate::date)
    val activityDates = activityByDate.keys.sortedDescending()
    var activityIndex = 0
    val pointsDescending = mutableListOf<NetWorthPoint>()

    targetMonths.forEach { monthId ->
        val month = parseReportMonth(monthId) ?: return@forEach
        val monthLastDay = reportDaysInMonth(month.year, month.month)
        val monthEndDate = "$monthId-${monthLastDay.toString().padStart(2, '0')}"
        val cutoffDate = if (monthEndDate > todayIsoDate) todayIsoDate else monthEndDate
        while (activityIndex < activityDates.size && activityDates[activityIndex] > cutoffDate) {
            activityByDate.getValue(activityDates[activityIndex]).forEach { activity ->
                if (activity.accountId in balances) {
                    balances[activity.accountId] = balances.getValue(activity.accountId) - activity.amountMinor
                }
            }
            activityIndex += 1
        }
        val converted = balances.mapNotNull { (id, balance) -> converter.convert(id, balance, monthEndDate)?.let { id to it } }
        val all = converted.map { it.second }
        pointsDescending +=
            NetWorthPoint(
                monthId,
                formatMonth(month.year, month.month),
                all.filter { it > 0 }.sum(),
                all.filter { it < 0 }.sumOf { -it },
            )
    }
    return pointsDescending.asReversed()
}

private fun reportMonthId(month: ReportMonth): String =
    "${month.year.toString().padStart(4, '0')}-${month.month.toString().padStart(2, '0')}"

private fun shiftReportMonth(
    month: ReportMonth,
    offset: Int,
): ReportMonth {
    val index = month.year * 12 + month.month - 1 + offset
    return ReportMonth(index / 12, index.mod(12) + 1)
}

private fun reportDaysInMonth(
    year: Int,
    month: Int,
): Int =
    when (month) {
        2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
