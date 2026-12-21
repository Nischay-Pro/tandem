package app.tandemforactual.ui.feature.reports

import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset
import app.tandemforactual.ui.design.feedback.LoadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ReportCurrentPeriodTest {
    @Test
    fun yearToDateEndsAtThePeriodHoldingToday() {
        val december =
            createReportWindow(
                "2026-11",
                ReportPeriodMode.RANGE,
                ReportRangePreset.YEAR_TO_DATE,
                "2026-12-10",
                emptyList(),
                "2026-11",
            )!!
        assertEquals("2026-01" to "2026-11", december.startMonthId to december.endMonthId)
        assertEquals(11, december.monthCount)
        val january =
            createReportWindow(
                "2026-12",
                ReportPeriodMode.RANGE,
                ReportRangePreset.YEAR_TO_DATE,
                "2027-01-10",
                emptyList(),
                "2026-12",
            )!!
        assertEquals(listOf("2026-12"), january.monthIds)
        assertEquals("2026-12-01" to "2027-01-10", january.startDate to january.throughDate)
        val ahead =
            createReportWindow(
                "2028-01",
                ReportPeriodMode.RANGE,
                ReportRangePreset.YEAR_TO_DATE,
                "2027-12-31",
                emptyList(),
                "2028-01",
            )!!
        assertEquals("2027-01" to "2028-01", ahead.startMonthId to ahead.endMonthId)
        assertEquals(13, ahead.monthCount)
    }

    @Test
    fun allTimeAndNetWorthEndAtThePeriodHoldingToday() {
        val history = createReportHistoryWindow(listOf("2026-09", "2026-12"), "2026-12-10", "2026-11")!!
        assertEquals(listOf("2026-09", "2026-10", "2026-11"), history.monthIds)
        val all =
            createReportWindow(
                "2026-11",
                ReportPeriodMode.RANGE,
                ReportRangePreset.ALL_TIME,
                "2026-12-10",
                listOf("2026-10"),
                "2026-11",
            )!!
        assertEquals(listOf("2026-10", "2026-11"), all.monthIds)
        val netWorth = netWorthReportWindow(ReportRangePreset.LAST_3_MONTHS, "2026-12-10", emptyList(), "2026-11")!!
        assertEquals(listOf("2026-09", "2026-10", "2026-11"), netWorth.monthIds)
        assertEquals("2026-12", netWorthReportWindow(ReportRangePreset.LAST_3_MONTHS, "2026-12-10", emptyList())!!.endMonthId)
    }

    @Test
    fun theRunningPeriodIsNotAFullMonthInTheAverage() {
        val points = listOf(point("2026-10", 40_000), point("2026-11", 5_000), point("2026-12", 0))
        val average = monthlySpendingAverage(points, currentMonthId = "2026-11")!!
        assertEquals(40_000L to 1, average.averageMinor to average.monthCount)
        val soFar = monthlySpendingAverage(points.drop(1), currentMonthId = "2026-11")!!
        assertTrue(soFar.isCurrentMonthSoFar)
        assertEquals(5_000L, soFar.averageMinor)
    }

    @Test
    fun loadedReportsKnowTheRunningPeriod() {
        val results =
            ReportResults(
                Result.success(emptyList()),
                Result.success(emptyList()),
                Result.success(emptyList()),
                Result.success(emptyList()),
                Result.success(emptyList()),
                currentPeriod = "2026-11",
            )
        val ready = assertIs<LoadState.Ready<ReportDataBundle>>(reportLoadState(results, null, hideAmounts = false))
        assertEquals("2026-11", ready.value.currentPeriod)
    }

    private fun point(
        monthId: String,
        spending: Long,
    ) = MonthlyMoneyPoint(monthId, monthId, 0, spending)
}
