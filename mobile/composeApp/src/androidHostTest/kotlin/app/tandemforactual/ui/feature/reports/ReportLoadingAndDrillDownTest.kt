package app.tandemforactual.ui.feature.reports

import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.OTHER_CATEGORY_CHART_ID
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_chart_point_income_spending
import app.tandemforactual.ui.generated.resources.reports_month_short_year
import app.tandemforactual.ui.generated.resources.reports_summary_category_spending
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportLoadingAndDrillDownTest {
    private val monthly =
        listOf(
            MonthlyMoneyPoint("2026-02", "February 2026", 300_000, 124_000),
            MonthlyMoneyPoint("2026-03", "March 2026", 200_000, 90_000),
        )
    private val categories =
        listOf(
            CategorySpendingPoint("food", "Food", 80_000),
            CategorySpendingPoint("rent", "Rent", 120_000),
        )
    private val window = createReportWindow("2026-03", ReportPeriodMode.RANGE, 2)!!

    private fun results(
        categories: Result<List<CategorySpendingPoint>>? = Result.success(this.categories),
        monthly: Result<List<MonthlyMoneyPoint>>? = Result.success(this.monthly),
    ) = ReportResults(
        categories,
        monthly,
        Result.success(this.monthly),
        Result.success(emptyList()),
        Result.success(emptyList()),
    )

    @Test
    fun reportsLoadUntilEveryQueryHasAnswered() {
        assertEquals(LoadState.Loading, reportLoadState(results(monthly = null), null, hideAmounts = false))
    }

    @Test
    fun aFailedQueryShowsAnError() {
        val failure = IllegalStateException("closed")
        val state = reportLoadState(results(categories = Result.failure(failure)), null, false)
        assertEquals(LoadState.Error(failure), state)
    }

    @Test
    fun loadedReportsCarryHideAmountsAndGoEmptyPerReport() {
        val state = reportLoadState(results(), null, hideAmounts = true)
        val ready = assertIs<LoadState.Ready<ReportDataBundle>>(state)
        assertTrue(ready.value.hideAmounts)
        assertEquals(LoadState.Empty, reportKindState(ReportKind.NET_WORTH, state))
        assertEquals(state, reportKindState(ReportKind.SPENDING_BY_CATEGORY, state))
        assertEquals(LoadState.Loading, reportKindState(ReportKind.NET_WORTH, LoadState.Loading))
    }

    @Test
    fun hideAmountsMasksSummariesCalloutsAndDescriptions() {
        val data = ReportDataBundle(categories, monthly, monthly, emptyList(), emptyList(), null, hideAmounts = true)
        assertEquals(HIDDEN_AMOUNT, data.money(124_000))
        assertEquals(
            pluralUiText(Res.plurals.reports_summary_category_spending, 2, HIDDEN_AMOUNT, formatInteger(2)),
            reportSummary(ReportKind.SPENDING_BY_CATEGORY, data),
        )
        assertEquals(
            uiText(Res.string.reports_chart_point_income_spending, "February 2026", HIDDEN_AMOUNT, HIDDEN_AMOUNT),
            reportChartPoints(ReportKind.INCOME_AND_SPENDING, data).first(),
        )
        val callout = reportCallout(ReportKind.SPENDING_OVER_TIME, ReportChartSelection(0), null, monthly, emptyList(), data)
        assertEquals("${reportMonthLabelShort("2026-02")} · $HIDDEN_AMOUNT", callout)
    }

    @Test
    fun customReportAmountsFollowHideAmounts() {
        val state = AppState()
        assertTrue(state.maskedCurrency(124_000).any(Char::isDigit))
        state.privacyModeEnabled = true
        assertEquals(HIDDEN_AMOUNT, state.maskedCurrency(124_000))
    }

    @Test
    fun calloutsNameTheMonthBeforeTheAmount() {
        val data = ReportDataBundle(categories, monthly, monthly, emptyList(), emptyList(), null)
        val income = reportCallout(ReportKind.INCOME_AND_SPENDING, ReportChartSelection(1, income = true), null, monthly, emptyList(), data)
        assertEquals("${reportMonthLabelShort("2026-03")} · ${data.money(200_000)}", income)
        assertNull(reportCallout(ReportKind.SPENDING_OVER_TIME, null, null, monthly, emptyList(), data))
    }

    @Test
    fun drillDownOpensACategoryOverThePeriodOrOneMonth() {
        assertEquals(
            ReportDrillDown("food", "Food", window),
            reportDrillDown(ReportKind.SPENDING_BY_CATEGORY, ReportChartSelection(0), categories, monthly, window),
        )
        val month = reportDrillDown(ReportKind.SPENDING_OVER_TIME, ReportChartSelection(1), categories, monthly, window)
        assertEquals(ReportDrillDown("", "", ReportWindow("2026-03-01", "2026-03-31", "2026-03", "2026-03", listOf("2026-03"))), month)
        val other = listOf(CategorySpendingPoint(OTHER_CATEGORY_CHART_ID, "Other", 1))
        assertNull(reportDrillDown(ReportKind.SPENDING_BY_CATEGORY, ReportChartSelection(0), other, monthly, window))
        assertNull(reportDrillDown(ReportKind.NET_WORTH, ReportChartSelection(0), categories, monthly, window))
        assertNull(reportDrillDown(ReportKind.SPENDING_OVER_TIME, null, categories, monthly, window))
        assertNull(reportMonthWindow("not-a-month"))
        assertEquals("2024-02-29", reportMonthWindow("2024-02")?.throughDate)
    }

    @Test
    fun drillDownTargetPassesTheChosenTransactionsOn() {
        val opened = mutableListOf<Triple<String, String, ReportWindow>>()
        val target = ReportDrillDownTarget(window) { id, name, chosen -> opened += Triple(id, name, chosen) }
        target.open(ReportDrillDown("rent", "Rent", window))
        assertEquals(listOf(Triple("rent", "Rent", window)), opened)
    }

    @Test
    fun monthLabelsShowTheYearOnJanuaryAndTheFirstMonth() {
        val march = formatShortMonthName(3)
        assertEquals(march.asUiText(), reportMonthAxisLabel("2026-03"))
        assertEquals(uiText(Res.string.reports_month_short_year, march, "26"), reportMonthAxisLabel("2026-03", withYear = true))
        assertEquals(uiText(Res.string.reports_month_short_year, formatShortMonthName(1), "26"), reportMonthAxisLabel("2026-01"))
        assertEquals("oops".asUiText(), reportMonthAxisLabel("oops"))
    }

    @Test
    fun barsStayNarrowWhenOneMonthFillsTheChart() {
        assertEquals(28f * 2f, reportSpendingBarWidth(600f, 2f))
        assertEquals(20f, reportSpendingBarWidth(40f, 2f))
        val pair = reportIncomeSpendingBars(1, 600f, 2f)
        assertEquals(56f, pair.width)
        val middle = (pair.incomeLeft + pair.spendingLeft + pair.width) / 2f
        assertEquals(900f, middle, 0.01f)
    }
}
