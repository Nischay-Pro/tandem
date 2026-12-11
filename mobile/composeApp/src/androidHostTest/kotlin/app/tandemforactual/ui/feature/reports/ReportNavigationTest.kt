package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.flow.FlowFilter
import app.tandemforactual.data.flow.FlowFilterField
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_any_of
import app.tandemforactual.ui.generated.resources.activity_search_category_group
import app.tandemforactual.ui.generated.resources.activity_search_income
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

    @Test
    fun flowDrillDownsKeepTheReportPeriodAndOpenGroupsOthersAndTotals() {
        val state = AppState()
        var opened: AppRoute? = null
        val filters =
            listOf(
                FlowFilter(FlowFilterField.CATEGORY_GROUP, listOf("bills"), "Bills"),
                FlowFilter(FlowFilterField.CATEGORY_GROUP, listOf("bills", "fun"), "Bills, Fun"),
                FlowFilter(FlowFilterField.CATEGORY, listOf("rent"), "Rent"),
                FlowFilter(FlowFilterField.CATEGORY, listOf("gas", "water"), "Gas, Water"),
                FlowFilter(FlowFilterField.PAYEE, listOf("shop"), "Shop"),
                FlowFilter(FlowFilterField.PAYEE, listOf("shop", "cafe"), "Shop, Cafe"),
                FlowFilter(FlowFilterField.ACCOUNT, listOf("bank"), "Bank"),
                FlowFilter(FlowFilterField.ACCOUNT, listOf("bank", "card"), "Bank, Card"),
                FlowFilter(FlowFilterField.INCOME, emptyList(), ""),
                FlowFilter(FlowFilterField.SPENDING, emptyList(), ""),
            )
        openReportFlowActivity(state, navigation { opened = it }, filters, reportMonthWindow("2026-03")!!)

        assertEquals(AppRoute.ACTIVITY_SEARCH, opened)
        assertEquals(
            listOf(
                ActivitySearchField.CATEGORY_GROUP to "bills",
                ActivitySearchField.CATEGORY_GROUP_IN to "bills,fun",
                ActivitySearchField.CATEGORY to "rent",
                ActivitySearchField.CATEGORY_IN to "gas,water",
                ActivitySearchField.PAYEE_CONTAINS to "shop",
                ActivitySearchField.PAYEE_IN to "shop,cafe",
                ActivitySearchField.ACCOUNT to "bank",
                ActivitySearchField.ACCOUNT_IN to "bank,card",
                ActivitySearchField.INCOME to "",
                ActivitySearchField.SPENDING to "",
                ActivitySearchField.DATE_MONTH to "2026-03",
            ),
            state.activitySearchFilters.map { it.field to it.value },
        )
        assertEquals(uiText(Res.string.activity_search_category_group, "Bills"), state.activitySearchFilters[0].label)
        assertEquals(uiText(Res.string.activity_search_any_of, "Gas, Water"), state.activitySearchFilters[3].label)
        assertEquals(uiText(Res.string.activity_search_income), state.activitySearchFilters[8].label)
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
