package app.tandemforactual.ui.reports

import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.feature.reports.dashboardCardDetail
import app.tandemforactual.ui.feature.reports.dashboardReport
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_dashboard_no_text
import app.tandemforactual.ui.generated.resources.reports_dashboard_not_drawn
import app.tandemforactual.ui.generated.resources.reports_dashboard_open_as_report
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
        assertEquals(Res.string.reports_dashboard_open_as_report, dashboardCardDetail(card("net-worth-card", null)))
        assertEquals(Res.string.reports_dashboard_not_drawn, dashboardCardDetail(card("calendar-card", null)))
        assertNull(dashboardCardDetail(card("markdown-card", "Hello")))
        assertEquals(Res.string.reports_dashboard_no_text, dashboardCardDetail(card("markdown-card", " ")))
    }

    private fun card(
        type: String,
        text: String?,
    ) = BudgetDashboardCard("id", type, "Title", text, 4)
}
