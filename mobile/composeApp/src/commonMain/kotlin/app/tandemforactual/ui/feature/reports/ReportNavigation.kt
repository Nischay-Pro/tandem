package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.flow.FlowFilter
import app.tandemforactual.data.flow.FlowFilterField
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_account_is
import app.tandemforactual.ui.generated.resources.activity_search_all_dates
import app.tandemforactual.ui.generated.resources.activity_search_category
import app.tandemforactual.ui.generated.resources.activity_search_date
import app.tandemforactual.ui.generated.resources.activity_search_date_between
import app.tandemforactual.ui.generated.resources.activity_search_payee_is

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
    val dateFilter = reportDateFilter(window)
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

/** The date filter Activity opens with for [window]: all dates, one month, or the months between. */
internal fun reportDateFilter(window: ReportWindow): ActivitySearchFilter =
    when {
        window.allDates -> {
            ActivitySearchFilter(
                ActivitySearchField.DATE_RANGE,
                "${window.startDate}..${window.throughDate}",
                uiText(Res.string.activity_search_date, uiText(Res.string.activity_search_all_dates)),
            )
        }

        window.monthCount == 1 -> {
            ActivitySearchFilter(
                ActivitySearchField.DATE_MONTH,
                window.endMonthId,
                uiText(Res.string.activity_search_date, reportMonthLabel(window.endMonthId)),
            )
        }

        else -> {
            ActivitySearchFilter(
                ActivitySearchField.DATE_RANGE,
                "${window.startDate}..${window.throughDate}",
                uiText(
                    Res.string.activity_search_date_between,
                    reportMonthLabel(window.startMonthId),
                    reportMonthLabel(window.endMonthId),
                ),
            )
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
    state.activitySearchFilters = filters.map(::flowActivityFilter) + reportDateFilter(window)
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}

internal fun flowActivityFilter(filter: FlowFilter): ActivitySearchFilter =
    when (filter.field) {
        FlowFilterField.PAYEE -> {
            ActivitySearchFilter(
                ActivitySearchField.PAYEE_CONTAINS,
                filter.id,
                uiText(Res.string.activity_search_payee_is, filter.name),
            )
        }

        FlowFilterField.CATEGORY -> {
            ActivitySearchFilter(
                ActivitySearchField.CATEGORY,
                filter.id,
                uiText(Res.string.activity_search_category, filter.name),
            )
        }

        FlowFilterField.ACCOUNT -> {
            ActivitySearchFilter(
                ActivitySearchField.ACCOUNT,
                filter.id,
                uiText(Res.string.activity_search_account_is, filter.name),
            )
        }
    }
