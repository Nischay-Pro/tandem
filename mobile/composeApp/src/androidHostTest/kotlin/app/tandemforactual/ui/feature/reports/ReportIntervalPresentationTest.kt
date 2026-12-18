package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.ReportInterval
import app.tandemforactual.data.planning.ReportMode
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_interval_quarterly
import app.tandemforactual.ui.generated.resources.reports_quarter_short
import kotlin.test.Test
import kotlin.test.assertEquals

class ReportIntervalPresentationTest {
    @Test
    fun namesEachInterval() {
        assertEquals(reportMonthAxisLabel("2026-11", withYear = true), reportIntervalLabel(ReportInterval.MONTHLY, "2026-11"))
        assertEquals(uiText(Res.string.reports_quarter_short, 1, "26"), reportIntervalLabel(ReportInterval.QUARTERLY, "2026-01"))
        assertEquals(uiText(Res.string.reports_quarter_short, 4, "25"), reportIntervalLabel(ReportInterval.QUARTERLY, "2025-10"))
        assertEquals("2026".asUiText(), reportIntervalLabel(ReportInterval.YEARLY, "2026"))
        assertEquals(formatLiveDate("2026-11-02").asUiText(), reportIntervalLabel(ReportInterval.WEEKLY, "2026-11-02"))
        assertEquals(formatLiveDate("2026-11-03").asUiText(), reportIntervalLabel(ReportInterval.DAILY, "2026-11-03"))
    }

    @Test
    fun summaryMentionsTheInterval() {
        val report = CustomReport("r", "R", interval = ReportInterval.QUARTERLY, mode = ReportMode.TIME)
        assertEquals(uiText(Res.string.reports_interval_quarterly), report.summary().last())
        assertEquals(2, report.copy(mode = ReportMode.TOTAL).summary().size)
    }
}
