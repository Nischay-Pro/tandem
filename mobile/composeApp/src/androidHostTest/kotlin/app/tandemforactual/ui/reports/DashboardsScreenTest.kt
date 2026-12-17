package app.tandemforactual.ui.reports

import androidx.compose.ui.graphics.Color
import app.tandemforactual.data.formula.FormulaValue
import app.tandemforactual.data.store.AgeOfMoneyGranularity
import app.tandemforactual.data.store.AgeOfMoneyTrend
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.CrossoverPoint
import app.tandemforactual.data.store.DashboardReportMeta
import app.tandemforactual.data.store.MonteCarloBand
import app.tandemforactual.data.store.SummaryCard
import app.tandemforactual.data.store.SummaryCardMeta
import app.tandemforactual.data.store.SummaryKind
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.feature.reports.CalendarMoney
import app.tandemforactual.ui.feature.reports.CrossoverLabels
import app.tandemforactual.ui.feature.reports.CrossoverMoney
import app.tandemforactual.ui.feature.reports.MonteCarloLabels
import app.tandemforactual.ui.feature.reports.ageOfMoneyColor
import app.tandemforactual.ui.feature.reports.ageOfMoneyPeriod
import app.tandemforactual.ui.feature.reports.ageOfMoneyTrendLabel
import app.tandemforactual.ui.feature.reports.calendarBarFraction
import app.tandemforactual.ui.feature.reports.crossoverMonthLabel
import app.tandemforactual.ui.feature.reports.crossoverPointTitle
import app.tandemforactual.ui.feature.reports.crossoverRows
import app.tandemforactual.ui.feature.reports.dashboardCardDetail
import app.tandemforactual.ui.feature.reports.dashboardReport
import app.tandemforactual.ui.feature.reports.formulaColor
import app.tandemforactual.ui.feature.reports.formulaText
import app.tandemforactual.ui.feature.reports.monteCarloAgeText
import app.tandemforactual.ui.feature.reports.monteCarloRows
import app.tandemforactual.ui.feature.reports.monteCarloSuccessText
import app.tandemforactual.ui.feature.reports.reportCardMeta
import app.tandemforactual.ui.feature.reports.summaryCardMonths
import app.tandemforactual.ui.feature.reports.summaryColor
import app.tandemforactual.ui.feature.reports.summaryText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_age_of_money_declining
import app.tandemforactual.ui.generated.resources.reports_age_of_money_improving
import app.tandemforactual.ui.generated.resources.reports_age_of_money_stable
import app.tandemforactual.ui.generated.resources.reports_dashboard_no_text
import app.tandemforactual.ui.generated.resources.reports_dashboard_not_drawn
import app.tandemforactual.ui.generated.resources.reports_dashboard_open_as_report
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

class DashboardsScreenTest {
    @Test
    fun chartCardsOpenTheirReportAndOthersSayWhereToSeeThem() {
        assertEquals(ReportKind.NET_WORTH, dashboardReport("net-worth-card"))
        assertEquals(ReportKind.INCOME_AND_SPENDING, dashboardReport("cash-flow-card"))
        assertEquals(ReportKind.SPENDING_BY_CATEGORY, dashboardReport("spending-card"))
        assertEquals(ReportKind.BUDGETED_AND_SPENT, dashboardReport("budget-analysis-card"))
        assertNull(dashboardReport("sankey-card"))
        assertEquals(Res.string.reports_dashboard_open_as_report, dashboardCardDetail(card("net-worth-card", null)))
        assertEquals(Res.string.reports_dashboard_not_drawn, dashboardCardDetail(card("calendar-card", null)))
        assertNull(dashboardCardDetail(card("markdown-card", "Hello")))
        assertEquals(Res.string.reports_dashboard_no_text, dashboardCardDetail(card("markdown-card", " ")))
        assertNull(dashboardCardDetail(card("custom-report", null)))
        assertEquals(Res.string.reports_dashboard_not_drawn, dashboardCardDetail(card("balance-forecast-card", null)))
    }

    @Test
    fun calendarAndAgeOfMoneyCardsPickTheirOwnSettings() {
        val meta = DashboardReportMeta(JsonObject(emptyMap()), JsonArray(emptyList()), null, AgeOfMoneyGranularity.MONTHLY)
        val calendar = BudgetDashboardCard("c", "calendar-card", "Days", null, 4, null, null, null, meta, null, null, null)
        assertEquals(meta, reportCardMeta("calendar-card")(calendar))
        assertNull(reportCardMeta("age-of-money-card")(calendar))
        assertNull(reportCardMeta("calendar-card")(card("calendar-card", null)))
    }

    @Test
    fun calendarDaysWriteTheirMoneyAndRoundBarsUpLikeActual() {
        assertEquals(0.13f, calendarBarFraction(0.1201))
        assertEquals(0f, calendarBarFraction(0.0))
        assertEquals(1f, calendarBarFraction(1.0))
        val shown = CalendarMoney(null, null)
        assertTrue(shown.amount(123_456).contains("1,234.56"))
        assertTrue(shown.spoken(123_456).contains("1,234.56"))
        assertTrue(shown.share(0.25).contains("25"))
        val hidden = CalendarMoney(null, "hidden")
        assertEquals(HIDDEN_AMOUNT, hidden.amount(123_456))
        assertEquals("hidden", hidden.spoken(123_456))
        assertEquals(HIDDEN_AMOUNT, hidden.share(0.25))
    }

    @Test
    fun ageOfMoneyCardsColourTheAgeAndNameTheTrendAndPeriod() {
        val palette = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.ACTUAL_PURPLE)
        assertEquals(palette.positive, ageOfMoneyColor(30, palette))
        assertEquals(palette.warning, ageOfMoneyColor(14, palette))
        assertEquals(palette.negative, ageOfMoneyColor(13, palette))
        assertEquals(Res.string.reports_age_of_money_improving, ageOfMoneyTrendLabel(AgeOfMoneyTrend.UP).second)
        assertEquals(Res.string.reports_age_of_money_declining, ageOfMoneyTrendLabel(AgeOfMoneyTrend.DOWN).second)
        assertEquals(Res.string.reports_age_of_money_stable, ageOfMoneyTrendLabel(AgeOfMoneyTrend.STABLE).second)
        assertTrue(ageOfMoneyPeriod("2026-03", short = false).contains("2026"))
        assertTrue(ageOfMoneyPeriod("2026-03", short = true).isNotEmpty())
        assertTrue(ageOfMoneyPeriod("2026-03-09", short = true).contains("9"))
    }

    @Test
    fun crossoverCardsListAMonthsFiguresAndHideThemInPrivacyMode() {
        val labels = CrossoverLabels("income", "expenses", "target", "savings")
        val history = CrossoverPoint("2026-02", 4_000, 3_000, 1_200_000, null, false)
        val projected = CrossoverPoint("2026-03", 4_100, 3_000, 1_230_000, 3_300, true)
        assertEquals(listOf("income" to 4_000L, "expenses" to 3_000L, "savings" to 1_200_000L), crossoverRows(history, labels))
        assertEquals(listOf("income", "expenses", "target", "savings"), crossoverRows(projected, labels).map { it.first })
        assertTrue(crossoverPointTitle(projected, "(projected)").endsWith(" (projected)"))
        assertTrue(crossoverPointTitle(history, "(projected)").contains("2026") && !crossoverPointTitle(history, "x").endsWith("x"))
        assertTrue(crossoverMonthLabel("2026-03", short = true).isNotEmpty())
        assertEquals("soon", crossoverMonthLabel("soon", short = false))
        assertTrue(CrossoverMoney(null, hideAmounts = false).amount(123_456).contains("1,234.56"))
        assertEquals(HIDDEN_AMOUNT, CrossoverMoney(null, hideAmounts = true).amount(123_456))
    }

    @Test
    fun monteCarloCardsListAYearsSpreadBestFirstAndWriteTheirShareAndAges() {
        val labels = MonteCarloLabels("best", "top", "median", "bottom", "worst")
        val band = MonteCarloBand(5, 10, 25, 50, 75, 90)
        assertEquals(
            listOf("best" to 90L, "top" to 75L, "median" to 50L, "bottom" to 25L, "worst" to 10L),
            monteCarloRows(band, labels),
        )
        assertTrue(monteCarloSuccessText(767).contains("76.7"))
        assertTrue(monteCarloSuccessText(1000).contains("100"))
        assertEquals("90", monteCarloAgeText(90.0))
        assertEquals("57.5", monteCarloAgeText(57.5))
        assertEquals("58.4", monteCarloAgeText(57.4 + 1))
    }

    @Test
    fun formulaCardsShowTextAsWrittenAndPickTheirColour() {
        assertEquals("Over", formulaText(FormulaValue.Text("Over"), null))
        assertEquals("true", formulaText(FormulaValue.Bool(true), null))
        assertEquals("", formulaText(FormulaValue.Empty, null))
        assertTrue(formulaText(FormulaValue.Number(12.5), null).contains("12.50"))
        val palette = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.ACTUAL_PURPLE)
        assertEquals(palette.negative, formulaColor("theme:errorText", palette))
        assertEquals(palette.warning, formulaColor("theme:warningText", palette))
        assertEquals(palette.positive, formulaColor("theme:noticeText", palette))
        assertEquals(palette.muted, formulaColor("theme:pageTextSubdued", palette))
        assertEquals(palette.text, formulaColor("theme:pageText", palette))
        assertEquals(Color(red = 255, green = 0, blue = 0), formulaColor("#f00", palette))
        assertEquals(Color(red = 0, green = 128, blue = 255), formulaColor(" #0080ff ", palette))
        assertNull(formulaColor("red", palette))
        assertNull(formulaColor("#zzzzzz", palette))
        assertNull(formulaColor(null, palette))
    }

    @Test
    fun summaryCardsShowTheNumberUnsignedAndColouredBySign() {
        assertTrue(summaryText(SummaryKind.SUM, -123_456.4, null).contains("1,234.56"))
        assertTrue(summaryText(SummaryKind.AVERAGE_PER_MONTH, 99.5, null).contains("1.00"))
        assertEquals("46.15%", summaryText(SummaryKind.PERCENTAGE, -46.15, null))
        val palette = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.ACTUAL_PURPLE)
        assertEquals(palette.positive, summaryColor(1.0, palette))
        assertEquals(palette.negative, summaryColor(-1.0, palette))
        assertEquals(palette.muted, summaryColor(0.0, palette))
    }

    @Test
    fun summaryCardsNameTheirMonths() {
        val none = JsonArray(emptyList())
        val meta = SummaryCardMeta(SummaryKind.SUM, JsonObject(emptyMap()), none, null, none, null, false)
        val one = summaryCardMonths(SummaryCard(meta, "2026-03", "2026-03", 0.0, emptySet()))
        assertTrue(one.contains("2026") && !one.contains("–"))
        assertTrue(summaryCardMonths(SummaryCard(meta, "2026-01", "2026-03", 0.0, emptySet())).contains("–"))
        assertEquals("bad", summaryCardMonths(SummaryCard(meta, "bad", "bad", 0.0, emptySet())))
    }

    private fun card(
        type: String,
        text: String?,
    ) = BudgetDashboardCard("id", type, "Title", text, 4, null, null, null, null, null, null, null)
}
