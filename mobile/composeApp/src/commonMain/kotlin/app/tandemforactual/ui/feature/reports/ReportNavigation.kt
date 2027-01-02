package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.flow.FlowDrill
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.ReportBalance
import app.tandemforactual.ui.core.ACTIVITY_SEARCH_VALUE_SEPARATOR
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_all_dates
import app.tandemforactual.ui.generated.resources.activity_search_category
import app.tandemforactual.ui.generated.resources.activity_search_date
import app.tandemforactual.ui.generated.resources.activity_search_date_between
import app.tandemforactual.ui.generated.resources.activity_search_money_flow
import app.tandemforactual.ui.generated.resources.activity_search_money_flow_total

/** Opens Activity filtered to [window], and to the category when [categoryId] or [categoryName] is given. */
internal fun openReportCategoryActivity(
    state: AppState,
    navigation: AppNavigation,
    categoryId: String,
    categoryName: String,
    window: ReportWindow,
) {
    state.activitySearchQuery = ""
    state.activitySearchFocusRequest += 1
    val dateFilter = reportDateFilter(window, state.monthStart, platformTodayIsoDate())
    val categoryFilter =
        if (categoryId.isBlank() && categoryName.isBlank()) {
            null
        } else {
            ActivitySearchFilter(
                ActivitySearchField.CATEGORY,
                if (state.selectedBudgetId.isBlank()) categoryName else categoryId.ifBlank { categoryName },
                uiText(Res.string.activity_search_category, named(categoryName)),
            )
        }
    state.activitySearchFilters = listOfNotNull(categoryFilter, dateFilter)
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}

/**
 * The date filter Activity opens with for [window]: the same days its totals count under [monthStart], up to [today]. A
 * finished calendar month opens as that month.
 */
internal fun reportDateFilter(
    window: ReportWindow,
    monthStart: MonthStart,
    today: String,
): ActivitySearchFilter {
    val days = reportCountingWindow(window, monthStart, today)
    val label =
        when {
            window.allDates -> {
                uiText(Res.string.activity_search_date, uiText(Res.string.activity_search_all_dates))
            }

            window.monthCount == 1 -> {
                uiText(Res.string.activity_search_date, reportMonthLabel(window.endMonthId))
            }

            else -> {
                uiText(
                    Res.string.activity_search_date_between,
                    reportMonthLabel(window.startMonthId),
                    reportMonthLabel(window.endMonthId),
                )
            }
        }
    val wholeMonth = !window.allDates && window.monthCount == 1 && monthStart.isCalendar && !days.soFar
    return if (wholeMonth) {
        ActivitySearchFilter(ActivitySearchField.DATE_MONTH, window.endMonthId, label)
    } else {
        ActivitySearchFilter(ActivitySearchField.DATE_RANGE, "${days.from}..${days.through}", label)
    }
}

/** Opens Activity on the transactions behind a money flow amount, on any date. */
internal fun openReportFlowActivity(
    state: AppState,
    navigation: AppNavigation,
    drill: FlowDrill,
) {
    state.activitySearchQuery = ""
    state.activitySearchFocusRequest += 1
    state.activitySearchFilters = listOf(flowActivityFilter(drill))
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}

private fun flowActivityFilter(drill: FlowDrill): ActivitySearchFilter =
    ActivitySearchFilter(
        ActivitySearchField.RECORD_IN,
        drill.ids.joinToString(ACTIVITY_SEARCH_VALUE_SEPARATOR),
        if (drill.name.isEmpty()) {
            uiText(Res.string.activity_search_money_flow_total)
        } else {
            uiText(Res.string.activity_search_money_flow, named(drill.name))
        },
    )

/**
 * Opens what a custom report's picked [slice] stands for, as Actual's graphs do: a Budgeted report opens the budget,
 * any other report Activity on the slice's transactions by [customReportActivityFilters].
 */
internal fun openCustomReportActivity(
    state: AppState,
    navigation: AppNavigation,
    source: CustomReportDrillSource,
    slice: ReportSeries,
) {
    val drill = slice.drill ?: return
    if (source.report.balanceType == ReportBalance.BUDGETED) {
        navigation.selectTab(AppRoute.BUDGET)
        return
    }
    state.activitySearchQuery = ""
    state.activitySearchFocusRequest += 1
    state.activitySearchFilters =
        customReportActivityFilters(source, drill, slice.name, formatCurrency(0L, state.budgetDisplaySettings), slice.named)
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}
