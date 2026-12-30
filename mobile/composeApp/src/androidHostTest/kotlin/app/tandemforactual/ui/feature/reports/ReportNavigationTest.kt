package app.tandemforactual.ui.feature.reports

import androidx.compose.ui.graphics.Color
import app.tandemforactual.data.flow.FlowFilter
import app.tandemforactual.data.flow.FlowFilterField
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.ReportBalance
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportHidden
import app.tandemforactual.data.planning.ReportSpecialRow
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_account_is
import app.tandemforactual.ui.generated.resources.activity_search_account_is_not
import app.tandemforactual.ui.generated.resources.activity_search_any_of
import app.tandemforactual.ui.generated.resources.activity_search_category
import app.tandemforactual.ui.generated.resources.activity_search_category_group
import app.tandemforactual.ui.generated.resources.activity_search_category_is_not
import app.tandemforactual.ui.generated.resources.activity_search_date_between
import app.tandemforactual.ui.generated.resources.activity_search_income
import app.tandemforactual.ui.generated.resources.activity_search_payee_is
import app.tandemforactual.ui.generated.resources.activity_search_spending_at_least
import app.tandemforactual.ui.generated.resources.activity_search_tag_set
import kotlin.test.Test
import kotlin.test.assertEquals

class ReportNavigationTest {
    @Test
    fun theDateFilterOpensTheDaysTheTotalsCount() {
        val calendar = MonthStart(1, previousWorkingDay = false)
        val payday = MonthStart(25, previousWorkingDay = false)
        val march = reportMonthWindow("2026-03")!!
        val range = createReportWindow("2026-03", ReportPeriodMode.RANGE, 3)!!

        assertEquals(
            ActivitySearchField.DATE_MONTH to "2026-03",
            reportDateFilter(march, calendar, "2026-12-15").let { it.field to it.value },
        )
        assertEquals("2026-03-01..2026-03-10", reportDateFilter(march, calendar, "2026-03-10").value)
        assertEquals("2026-03-25..2026-04-24", reportDateFilter(march, payday, "2026-12-15").value)
        assertEquals("2026-01-25..2026-04-24", reportDateFilter(range, payday, "2026-12-15").value)
        assertEquals(ActivitySearchField.DATE_RANGE, reportDateFilter(range, payday, "2026-12-15").field)
    }

    @Test
    fun aDashboardCardOpensItsOwnDaysWhateverTheMonthStart() {
        val payday = MonthStart(25, previousWorkingDay = false)
        val card = ReportWindow("2026-03-01", "2026-03-31", "2026-03", "2026-03", listOf("2026-03"), exactDays = true)
        assertEquals("2026-03-01..2026-03-31", reportDateFilter(card, payday, "2026-12-15").value)
        assertEquals("2026-03-01..2026-03-10", reportDateFilter(card, payday, "2026-03-10").value)
    }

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
                ActivitySearchField.PAYEE_IN to "shop",
                ActivitySearchField.PAYEE_IN to "shop,cafe",
                ActivitySearchField.ACCOUNT to "bank",
                ActivitySearchField.ACCOUNT_IN to "bank,card",
                ActivitySearchField.INCOME to "",
                ActivitySearchField.SPENDING to "",
                ActivitySearchField.DATE_MONTH to "2026-03",
            ),
            state.activitySearchFilters.map { it.field to it.value },
        )
        assertEquals(uiText(Res.string.activity_search_category_group, named("Bills")), state.activitySearchFilters[0].label)
        assertEquals(uiText(Res.string.activity_search_any_of, named("Gas, Water")), state.activitySearchFilters[3].label)
        assertEquals(uiText(Res.string.activity_search_income), state.activitySearchFilters[8].label)
    }

    @Test
    fun aSliceOpensItsTransactionsInsideEveryReportFilterAndLeavesOutWhatTheReportHides() {
        val state = AppState()
        var opened: AppRoute? = null
        val report =
            CustomReport(
                "r",
                "R",
                accountIds = listOf("card"),
                categoryIds = listOf("food", "rent"),
                payeeIds = listOf("cafe"),
                matchAny = true,
            )
        val source =
            CustomReportDrillSource(report, drillResult.copy(hidden = ReportHidden(listOf("gifts"), listOf("brokerage"))), drillNames)
        openCustomReportActivity(state, navigation { opened = it }, source, slice(ReportDrill(ReportGrouping.CATEGORY, "food")))

        assertEquals(AppRoute.ACTIVITY_SEARCH, opened)
        assertEquals(1, state.activitySearchFocusRequest)
        assertEquals(
            listOf(
                ActivitySearchField.ACCOUNT_IN to "card",
                ActivitySearchField.CATEGORY_IN to "food,rent",
                ActivitySearchField.PAYEE_IN to "cafe",
                ActivitySearchField.CATEGORY_IN to "food",
                ActivitySearchField.DATE_RANGE to "2026-06-01..2026-11-30",
                ActivitySearchField.OUTFLOW_AT_LEAST to "0",
                ActivitySearchField.CATEGORY_NOT_IN to "gifts",
                ActivitySearchField.ACCOUNT_NOT_IN to "brokerage",
            ),
            state.activitySearchFilters.map { it.field to it.value },
        )
        assertEquals(
            listOf(
                uiText(Res.string.activity_search_account_is, named("Card")),
                uiText(Res.string.activity_search_any_of, named("Food, Rent")),
                uiText(Res.string.activity_search_payee_is, named("Cafe")),
                uiText(Res.string.activity_search_category, named("Food")),
                uiText(Res.string.activity_search_date_between, formatLiveDate("2026-06-01"), formatLiveDate("2026-11-30")),
                uiText(Res.string.activity_search_spending_at_least, formatCurrency(0L)),
                uiText(Res.string.activity_search_category_is_not, named("Gifts")),
                uiText(Res.string.activity_search_account_is_not, named("Brokerage")),
            ),
            state.activitySearchFilters.map { it.label },
        )
    }

    @Test
    fun eachSliceAndBalanceTypeFiltersAsActualDoes() {
        fun fields(
            drill: ReportDrill,
            balance: ReportBalance = ReportBalance.NET,
        ) = customReportActivityFilters(
            CustomReportDrillSource(CustomReport("r", "R", balanceType = balance), drillResult, drillNames),
            drill,
            "Name",
            "0",
        ).map { it.field to it.value }
        val dates = ActivitySearchField.DATE_RANGE to "2026-06-01..2026-11-30"

        assertEquals(listOf(ActivitySearchField.CATEGORY_GROUP_IN to "bills", dates), fields(ReportDrill(ReportGrouping.GROUP, "bills")))
        assertEquals(ActivitySearchField.CATEGORY_GROUP_IN to "bills", fields(ReportDrill(ReportGrouping.CATEGORY_GROUP, "bills")).first())
        assertEquals(ActivitySearchField.PAYEE_IN to "shop", fields(ReportDrill(ReportGrouping.PAYEE, "shop")).first())
        assertEquals(ActivitySearchField.ACCOUNT_IN to "bank", fields(ReportDrill(ReportGrouping.ACCOUNT, "bank")).first())
        assertEquals(
            listOf(ActivitySearchField.TRANSFER to "", dates),
            fields(ReportDrill(ReportGrouping.CATEGORY, null, ReportSpecialRow.TRANSFERS)),
        )
        listOf(ReportSpecialRow.UNCATEGORIZED, ReportSpecialRow.OFF_BUDGET, ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET).forEach {
            assertEquals(listOf(dates), fields(ReportDrill(ReportGrouping.CATEGORY, null, it)))
        }
        val food = ReportDrill(ReportGrouping.CATEGORY, "food")
        assertEquals(ActivitySearchField.INFLOW_AT_LEAST to "0", fields(food, ReportBalance.DEPOSIT).last())
        listOf(ReportBalance.NET_PAYMENT, ReportBalance.NET_DEPOSIT, ReportBalance.BUDGETED).forEach {
            assertEquals(listOf(ActivitySearchField.CATEGORY_IN to "food", dates), fields(food, it))
        }
    }

    @Test
    fun aTagSliceOpensExactlyItsTagsAndAnIntervalSliceItsOwnDays() {
        val result =
            drillResult.copy(
                tagScope = listOf("trip", "Weekly", "food"),
                intervalDays = mapOf("2026-07" to ("2026-07-01" to "2026-07-31")),
            )

        fun filters(
            drill: ReportDrill,
            name: String,
        ) = customReportActivityFilters(
            CustomReportDrillSource(CustomReport("r", "R", balanceType = ReportBalance.NET), result, drillNames),
            drill,
            name,
            "0",
        )
        val dates =
            ActivitySearchFilter(
                ActivitySearchField.DATE_RANGE,
                "2026-06-01..2026-11-30",
                uiText(Res.string.activity_search_date_between, formatLiveDate("2026-06-01"), formatLiveDate("2026-11-30")),
            )

        assertEquals(
            listOf(
                ActivitySearchFilter(
                    ActivitySearchField.TAG_SET,
                    "trip food#Weekly",
                    uiText(Res.string.activity_search_tag_set, named("#food + #trip")),
                ),
                dates,
            ),
            filters(ReportDrill(ReportGrouping.TAG, "tag-group:t3:t1", tags = listOf("trip", "food")), "#food + #trip"),
        )
        assertEquals(
            ActivitySearchField.TAG_SET to "#trip Weekly food",
            filters(ReportDrill(ReportGrouping.TAG, "tag-group:untagged", ReportSpecialRow.UNTAGGED), "Untagged").first().let {
                it.field to
                    it.value
            },
        )
        assertEquals(
            listOf(
                ActivitySearchFilter(
                    ActivitySearchField.DATE_RANGE,
                    "2026-07-01..2026-07-31",
                    uiText(Res.string.activity_search_date_between, formatLiveDate("2026-07-01"), formatLiveDate("2026-07-31")),
                ),
            ),
            filters(ReportDrill(ReportGrouping.INTERVAL, "2026-07"), "2026-07"),
        )
        assertEquals(listOf(dates), filters(ReportDrill(ReportGrouping.INTERVAL, "2026-08"), "2026-08"))
    }

    @Test
    fun aBudgetedSliceOpensTheBudgetAndASliceWithoutRecordsOpensNothing() {
        val state = AppState()
        val routes = mutableListOf<AppRoute>()
        val budgeted = CustomReportDrillSource(CustomReport("r", "R", balanceType = ReportBalance.BUDGETED), drillResult, drillNames)
        openCustomReportActivity(state, navigation(routes::add, routes::add), budgeted, slice(ReportDrill(ReportGrouping.CATEGORY, "food")))
        assertEquals(listOf(AppRoute.BUDGET), routes)
        openCustomReportActivity(
            state,
            navigation(routes::add, routes::add),
            budgeted,
            slice(ReportDrill(ReportGrouping.INTERVAL, "2026-07")),
        )
        assertEquals(listOf(AppRoute.BUDGET, AppRoute.BUDGET), routes)
        openCustomReportActivity(state, navigation(routes::add, routes::add), budgeted, slice(null))
        openCustomReportActivity(state, navigation(routes::add, routes::add), budgeted.copyWith(ReportBalance.PAYMENT), slice(null))
        assertEquals(listOf(AppRoute.BUDGET, AppRoute.BUDGET), routes)
        assertEquals(emptyList(), state.activitySearchFilters)
    }

    private fun CustomReportDrillSource.copyWith(balance: ReportBalance) =
        CustomReportDrillSource(report.copy(balanceType = balance), result, names)

    private fun slice(drill: ReportDrill?) = ReportSeries("Food", Color.Black, -500, 500, emptyList(), drill)

    private val drillResult = CustomReportResult("2026-06-01", "2026-11-30", emptyList(), 0, 0, emptyList(), emptyList(), emptyMap())

    private val drillNames =
        ReportNames(
            RecordNames(
                mapOf("food" to "Food", "rent" to "Rent", "gifts" to "Gifts"),
                mapOf("cafe" to "Cafe", "shop" to "Shop"),
                mapOf("card" to "Card", "bank" to "Bank", "brokerage" to "Brokerage"),
                RecordNameFallbacks("Uncategorized", "Deleted category", "No payee", "Deleted payee", "No account", "Deleted account"),
            ),
            mapOf("bills" to "Bills"),
            emptyMap(),
        )

    private fun navigation(
        onTab: (AppRoute) -> Unit = {},
        onOpen: (AppRoute) -> Unit,
    ) = AppNavigation(
        open = onOpen,
        reset = {},
        replaceTop = {},
        newTransaction = { _ -> },
        selectTab = onTab,
        back = {},
        backToList = {},
    )
}
