package app.tandemforactual.ui.feature.reports

import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState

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
    val dateFilter =
        when {
            window.allDates -> {
                ActivitySearchFilter(
                    ActivitySearchField.DATE_RANGE,
                    "${window.startDate}..${window.throughDate}",
                    "Date: All dates",
                )
            }

            window.monthCount == 1 -> {
                ActivitySearchFilter(
                    ActivitySearchField.DATE_MONTH,
                    window.endMonthId,
                    "Date: ${reportMonthLabel(window.endMonthId)}",
                )
            }

            else -> {
                ActivitySearchFilter(
                    ActivitySearchField.DATE_RANGE,
                    "${window.startDate}..${window.throughDate}",
                    "Date: ${reportMonthLabel(window.startMonthId)} – ${reportMonthLabel(window.endMonthId)}",
                )
            }
        }
    val categoryFilter =
        if (categoryId.isBlank() && categoryName.isBlank()) {
            null
        } else {
            ActivitySearchFilter(
                ActivitySearchField.CATEGORY,
                if (state.selectedBudgetId.isBlank()) categoryName else categoryId.ifBlank { categoryName },
                "Category: $categoryName",
            )
        }
    state.activitySearchFilters = listOfNotNull(categoryFilter, dateFilter)
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}
