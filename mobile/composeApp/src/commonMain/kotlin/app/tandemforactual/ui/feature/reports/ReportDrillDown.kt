package app.tandemforactual.ui.feature.reports

import app.tandemforactual.ui.core.OTHER_CATEGORY_CHART_ID
import app.tandemforactual.ui.core.state.ReportKind

/** The report's period and how to open Activity for a category and period, given to charts that drill down. */
internal class ReportDrillDownTarget(
    val window: ReportWindow,
    val openActivity: (categoryId: String, categoryName: String, window: ReportWindow) -> Unit,
) {
    fun open(drill: ReportDrillDown) = openActivity(drill.categoryId, drill.categoryName, drill.window)
}

/** The transactions behind one chart element: a category over the report's period, or every transaction in one month. */
internal data class ReportDrillDown(
    val categoryId: String,
    val categoryName: String,
    val window: ReportWindow,
)

internal fun reportDrillDown(
    kind: ReportKind,
    selection: ReportChartSelection?,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    window: ReportWindow,
): ReportDrillDown? {
    if (selection == null) return null
    return when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> {
            categories
                .getOrNull(selection.index)
                ?.takeIf { it.categoryId != OTHER_CATEGORY_CHART_ID }
                ?.let { ReportDrillDown(it.categoryId, it.category, window) }
        }

        ReportKind.SPENDING_OVER_TIME, ReportKind.INCOME_AND_SPENDING -> {
            monthly.getOrNull(selection.index)?.let(::reportMonthDrillDown)
        }

        ReportKind.BUDGETED_AND_SPENT, ReportKind.NET_WORTH -> {
            null
        }
    }
}

internal fun reportMonthDrillDown(point: MonthlyMoneyPoint): ReportDrillDown? =
    reportMonthWindow(point.monthId)?.let { ReportDrillDown("", "", it) }
