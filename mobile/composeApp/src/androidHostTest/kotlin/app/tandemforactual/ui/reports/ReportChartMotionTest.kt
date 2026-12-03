package app.tandemforactual.ui.reports

import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.charts.areaChartLabelX
import app.tandemforactual.ui.feature.reports.ReportChartSelection
import app.tandemforactual.ui.feature.reports.reportBarReveal
import app.tandemforactual.ui.feature.reports.reportScrubSelectionAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportChartMotionTest {
    @Test
    fun barsGrowLeftToRightAndAllFinishTogether() {
        assertEquals(0f, reportBarReveal(0f, 0, 6))
        assertEquals(1f, reportBarReveal(1f, 5, 6))
        assertEquals(1f, reportBarReveal(1f, 0, 6))
        assertTrue(reportBarReveal(0.3f, 0, 6) > reportBarReveal(0.3f, 5, 6))
        assertEquals(0f, reportBarReveal(0.3f, 5, 6))
        assertEquals(1f, reportBarReveal(1f, 0, 1))
    }

    @Test
    fun draggingPicksTheMonthUnderTheFinger() {
        assertEquals(ReportChartSelection(2), reportScrubSelectionAt(ReportKind.SPENDING_OVER_TIME, 6, 250f, 600f, 1f))
        assertEquals(ReportChartSelection(5), reportScrubSelectionAt(ReportKind.NET_WORTH, 6, 900f, 600f, 1f))
        assertEquals(ReportChartSelection(0, income = true), reportScrubSelectionAt(ReportKind.INCOME_AND_SPENDING, 6, 20f, 600f, 1f))
        assertEquals(ReportChartSelection(0, income = false), reportScrubSelectionAt(ReportKind.INCOME_AND_SPENDING, 6, 80f, 600f, 1f))
        assertNull(reportScrubSelectionAt(ReportKind.SPENDING_BY_CATEGORY, 6, 20f, 600f, 1f))
        assertNull(reportScrubSelectionAt(ReportKind.SPENDING_OVER_TIME, 0, 20f, 600f, 1f))
    }

    @Test
    fun guideLabelsCentreOnTheirPointWithoutLeavingTheChart() {
        assertEquals(80f, areaChartLabelX(100f, 40f, 300f))
        assertEquals(0f, areaChartLabelX(5f, 40f, 300f))
        assertEquals(260f, areaChartLabelX(295f, 40f, 300f))
        assertEquals(0f, areaChartLabelX(10f, 400f, 300f))
    }
}
