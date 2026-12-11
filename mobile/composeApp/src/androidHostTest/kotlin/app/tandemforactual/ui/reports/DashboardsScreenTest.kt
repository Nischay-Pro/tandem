package app.tandemforactual.ui.reports

import androidx.compose.ui.graphics.Color
import app.tandemforactual.data.formula.FormulaValue
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.feature.reports.dashboardCardDetail
import app.tandemforactual.ui.feature.reports.dashboardReport
import app.tandemforactual.ui.feature.reports.formulaColor
import app.tandemforactual.ui.feature.reports.formulaText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_dashboard_no_text
import app.tandemforactual.ui.generated.resources.reports_dashboard_not_drawn
import app.tandemforactual.ui.generated.resources.reports_dashboard_open_as_report
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DashboardsScreenTest {
    @Test
    fun chartCardsOpenTheirReportAndOthersSayWhereToSeeThem() {
        assertEquals(ReportKind.NET_WORTH, dashboardReport("net-worth-card"))
        assertEquals(ReportKind.INCOME_AND_SPENDING, dashboardReport("cash-flow-card"))
        assertEquals(ReportKind.SPENDING_BY_CATEGORY, dashboardReport("spending-card"))
        assertNull(dashboardReport("sankey-card"))
        assertEquals(Res.string.reports_dashboard_open_as_report, dashboardCardDetail(card("net-worth-card", null)))
        assertEquals(Res.string.reports_dashboard_not_drawn, dashboardCardDetail(card("calendar-card", null)))
        assertNull(dashboardCardDetail(card("markdown-card", "Hello")))
        assertEquals(Res.string.reports_dashboard_no_text, dashboardCardDetail(card("markdown-card", " ")))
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

    private fun card(
        type: String,
        text: String?,
    ) = BudgetDashboardCard("id", type, "Title", text, 4, null, null)
}
