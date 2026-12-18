package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.flow.FlowFilter
import app.tandemforactual.data.flow.FlowFilterField
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.ui.core.ACTIVITY_SEARCH_VALUE_SEPARATOR
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_account_is
import app.tandemforactual.ui.generated.resources.activity_search_all_dates
import app.tandemforactual.ui.generated.resources.activity_search_any_of
import app.tandemforactual.ui.generated.resources.activity_search_category
import app.tandemforactual.ui.generated.resources.activity_search_category_group
import app.tandemforactual.ui.generated.resources.activity_search_date
import app.tandemforactual.ui.generated.resources.activity_search_date_between
import app.tandemforactual.ui.generated.resources.activity_search_income
import app.tandemforactual.ui.generated.resources.activity_search_payee_is
import app.tandemforactual.ui.generated.resources.activity_search_spending
import org.jetbrains.compose.resources.StringResource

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
                uiText(Res.string.activity_search_category, categoryName),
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

/** Opens Activity filtered to [window] and to the payee, category or account each of [filters] names. */
internal fun openReportFlowActivity(
    state: AppState,
    navigation: AppNavigation,
    filters: List<FlowFilter>,
    window: ReportWindow,
) {
    state.activitySearchQuery = ""
    state.activitySearchFocusRequest += 1
    state.activitySearchFilters = filters.map(::flowActivityFilter) + reportDateFilter(window, state.monthStart, platformTodayIsoDate())
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}

internal fun flowActivityFilter(filter: FlowFilter): ActivitySearchFilter =
    when (filter.field) {
        FlowFilterField.PAYEE -> {
            recordFilter(filter, ActivitySearchField.PAYEE_CONTAINS, Res.string.activity_search_payee_is, ActivitySearchField.PAYEE_IN)
        }

        FlowFilterField.CATEGORY -> {
            recordFilter(filter, ActivitySearchField.CATEGORY, Res.string.activity_search_category, ActivitySearchField.CATEGORY_IN)
        }

        FlowFilterField.ACCOUNT -> {
            recordFilter(filter, ActivitySearchField.ACCOUNT, Res.string.activity_search_account_is, ActivitySearchField.ACCOUNT_IN)
        }

        FlowFilterField.CATEGORY_GROUP -> {
            recordFilter(
                filter,
                ActivitySearchField.CATEGORY_GROUP,
                Res.string.activity_search_category_group,
                ActivitySearchField.CATEGORY_GROUP_IN,
            )
        }

        FlowFilterField.INCOME -> {
            ActivitySearchFilter(ActivitySearchField.INCOME, "", uiText(Res.string.activity_search_income))
        }

        FlowFilterField.SPENDING -> {
            ActivitySearchFilter(ActivitySearchField.SPENDING, "", uiText(Res.string.activity_search_spending))
        }
    }

/** One record's filter, or a filter for any of several records, as an Other node folds them in. */
private fun recordFilter(
    filter: FlowFilter,
    field: ActivitySearchField,
    label: StringResource,
    anyOfField: ActivitySearchField,
): ActivitySearchFilter {
    val id = filter.ids.singleOrNull()
    return if (id != null) {
        ActivitySearchFilter(field, id, uiText(label, filter.name))
    } else {
        ActivitySearchFilter(
            anyOfField,
            filter.ids.joinToString(ACTIVITY_SEARCH_VALUE_SEPARATOR),
            uiText(Res.string.activity_search_any_of, filter.name),
        )
    }
}

/**
 * Opens Activity on the transactions behind a custom report's [drill] between [from] and [to], as Actual's graphs open
 * a picked slice's transactions.
 */
internal fun openCustomReportActivity(
    state: AppState,
    navigation: AppNavigation,
    drill: ReportDrill,
    name: String,
    from: String,
    to: String,
) {
    state.activitySearchQuery = ""
    state.activitySearchFocusRequest += 1
    state.activitySearchFilters = customReportActivityFilters(drill, name, from, to)
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}

/** The Activity filters for a custom report's [drill] named [name], from [from] to [to]. */
internal fun customReportActivityFilters(
    drill: ReportDrill,
    name: String,
    from: String,
    to: String,
): List<ActivitySearchFilter> {
    val field =
        when (drill.grouping) {
            ReportGrouping.CATEGORY -> FlowFilterField.CATEGORY
            ReportGrouping.GROUP, ReportGrouping.CATEGORY_GROUP -> FlowFilterField.CATEGORY_GROUP
            ReportGrouping.PAYEE -> FlowFilterField.PAYEE
            ReportGrouping.ACCOUNT -> FlowFilterField.ACCOUNT
            ReportGrouping.TAG, ReportGrouping.INTERVAL -> null
        }
    val dates =
        ActivitySearchFilter(
            ActivitySearchField.DATE_RANGE,
            "$from..$to",
            uiText(Res.string.activity_search_date_between, formatLiveDate(from), formatLiveDate(to)),
        )
    return listOfNotNull(field?.let { flowActivityFilter(FlowFilter(it, listOf(drill.key), name)) }, dates)
}
