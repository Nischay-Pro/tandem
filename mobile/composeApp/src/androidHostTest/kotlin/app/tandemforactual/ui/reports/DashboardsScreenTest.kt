package app.tandemforactual.ui.reports

import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.feature.reports.dashboardCardDetail
import app.tandemforactual.ui.feature.reports.dashboardReport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DashboardsScreenTest {
    @Test
    fun chartCardsOpenTheirReportAndOthersSayWhereToSeeThem() {
        assertEquals(ReportKind.NET_WORTH, dashboardReport("net-worth-card"))
        assertEquals(ReportKind.INCOME_AND_SPENDING, dashboardReport("cash-flow-card"))
        assertEquals(ReportKind.SPENDING_BY_CATEGORY, dashboardReport("spending-card"))
        assertNull(dashboardReport("sankey-card"))
        assertEquals("Open it as a Tandem report", dashboardCardDetail(card("net-worth-card", null)))
        assertEquals("Shown in Actual on the desktop; Tandem doesn’t draw this card yet", dashboardCardDetail(card("calendar-card", null)))
        assertNull(dashboardCardDetail(card("markdown-card", "Hello")))
        assertEquals("No text yet", dashboardCardDetail(card("markdown-card", " ")))
    }

    private fun card(
        type: String,
        text: String?,
    ) = BudgetDashboardCard("id", type, "Title", text, 4)
}
