package app.tandemforactual.ui.feature.reports

import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals

class ReportNavigationTest {
    @Test
    fun aMonthWithoutACategoryOpensEveryTransactionThatMonth() {
        val state = AppState()
        var opened: AppRoute? = null
        openReportCategoryActivity(state, navigation { opened = it }, "", "", reportMonthWindow("2026-03")!!)

        assertEquals(AppRoute.ACTIVITY_SEARCH, opened)
        assertEquals(listOf(ActivitySearchField.DATE_MONTH), state.activitySearchFilters.map { it.field })
        assertEquals("2026-03", state.activitySearchFilters.single().value)
    }

    @Test
    fun aCategoryKeepsItsCategoryFilter() {
        val state = AppState()
        openReportCategoryActivity(state, navigation {}, "food", "Food", reportMonthWindow("2026-03")!!)

        assertEquals(
            listOf(ActivitySearchField.CATEGORY, ActivitySearchField.DATE_MONTH),
            state.activitySearchFilters.map { it.field },
        )
    }

    private fun navigation(onOpen: (AppRoute) -> Unit) =
        AppNavigation(
            open = onOpen,
            reset = {},
            replaceTop = {},
            newTransaction = { _ -> },
            selectTab = {},
            back = {},
            backToList = {},
        )
}
