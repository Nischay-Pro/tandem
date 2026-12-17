package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportGraphsTest {
    private val report = CustomReport("r", "R")

    private fun CustomReport.groupings() = ReportGrouping.entries.filter(::offers)

    private fun CustomReport.balances() = ReportBalance.entries.filter(::offers)

    @Test
    fun offersActualsGraphsInEachMode() {
        assertEquals(listOf(ReportGraph.TABLE, ReportGraph.BAR, ReportGraph.AREA, ReportGraph.DONUT), ReportMode.TOTAL.graphs)
        assertEquals(listOf(ReportGraph.TABLE, ReportGraph.STACKED_BAR, ReportGraph.LINE), ReportMode.TIME.graphs)
        assertEquals(ReportMode.TOTAL to ReportGraph.BAR, report.mode to report.graph)
    }

    @Test
    fun greysOutGroupingsAndBalancesAsActualDoes() {
        val all = ReportGrouping.entries
        assertEquals(all - ReportGrouping.CATEGORY_GROUP, report.groupings())
        assertEquals(all, report.copy(graph = ReportGraph.DONUT).groupings())
        assertEquals(listOf(ReportGrouping.INTERVAL), report.copy(graph = ReportGraph.AREA).groupings())
        val time = report.copy(mode = ReportMode.TIME, graph = ReportGraph.LINE)
        assertEquals(all - ReportGrouping.CATEGORY_GROUP - ReportGrouping.INTERVAL, time.groupings())
        val budgeted = report.copy(graph = ReportGraph.DONUT, balanceType = ReportBalance.BUDGETED)
        assertEquals(
            listOf(ReportGrouping.CATEGORY, ReportGrouping.GROUP, ReportGrouping.CATEGORY_GROUP, ReportGrouping.INTERVAL),
            budgeted.groupings(),
        )
        assertEquals(ReportBalance.entries - ReportBalance.NET, report.copy(graph = ReportGraph.DONUT).balances())
        val table = time.copy(graph = ReportGraph.TABLE)
        assertEquals(ReportBalance.entries - ReportBalance.NET_PAYMENT - ReportBalance.NET_DEPOSIT, table.balances())
        assertEquals(ReportBalance.entries, report.copy(grouping = ReportGrouping.INTERVAL).balances())
        assertEquals(ReportBalance.entries, report.balances())
    }

    @Test
    fun turnsOffLegendLabelsSortAndTrendLinesByGraph() {
        assertFalse(report.copy(graph = ReportGraph.TABLE).legendOffered)
        assertFalse(report.copy(graph = ReportGraph.TABLE).labelsOffered)
        assertTrue(report.legendOffered && report.labelsOffered && report.sortOffered)
        assertFalse(report.copy(graph = ReportGraph.AREA).legendOffered)
        assertTrue(report.copy(graph = ReportGraph.AREA).labelsOffered)
        assertFalse(report.copy(graph = ReportGraph.AREA).sortOffered)
        assertFalse(report.copy(grouping = ReportGrouping.INTERVAL).sortOffered)
        val line = report.copy(mode = ReportMode.TIME, graph = ReportGraph.LINE)
        assertTrue(line.legendOffered)
        assertFalse(line.labelsOffered || line.sortOffered)
        assertTrue(line.trendLinesOffered)
        assertFalse(report.trendLinesOffered)
        val timeTable = line.copy(graph = ReportGraph.TABLE, grouping = ReportGrouping.INTERVAL)
        assertTrue(timeTable.sortOffered)
        assertFalse(report.copy(graph = ReportGraph.LINE).legendOffered)
    }

    @Test
    fun switchingGraphsMovesOptionsAndSortsAsActualDoes() {
        val area = report.copy(balanceType = ReportBalance.NET, sortBy = ReportSort.NAME).withGraph(ReportGraph.AREA)
        assertEquals(ReportGrouping.INTERVAL, area.grouping)
        assertEquals(ReportBalance.NET, area.balanceType)
        assertEquals(ReportSort.DESCENDING, area.sortBy)
        val donut = report.copy(balanceType = ReportBalance.NET).withGraph(ReportGraph.DONUT)
        assertEquals(ReportBalance.PAYMENT, donut.balanceType)
        assertEquals(ReportSort.BUDGET, report.withGraph(ReportGraph.TABLE).sortBy)
        val split = report.copy(graph = ReportGraph.DONUT, grouping = ReportGrouping.CATEGORY_GROUP).withGraph(ReportGraph.BAR)
        assertEquals(ReportGrouping.CATEGORY, split.grouping)
    }

    @Test
    fun switchingModesSwapsGraphsAsActualDoes() {
        val stacked = report.copy(sortBy = ReportSort.NAME).withMode(ReportMode.TIME)
        assertEquals(ReportGraph.STACKED_BAR, stacked.graph)
        assertEquals(ReportSort.NAME, stacked.sortBy)
        assertEquals(ReportGraph.BAR, stacked.withMode(ReportMode.TOTAL).graph)
        assertEquals(ReportGraph.TABLE, report.copy(graph = ReportGraph.DONUT).withMode(ReportMode.TIME).graph)
        assertEquals(ReportGraph.TABLE, stacked.copy(graph = ReportGraph.LINE).withMode(ReportMode.TOTAL).graph)
        val interval = report.copy(graph = ReportGraph.AREA, grouping = ReportGrouping.INTERVAL).withMode(ReportMode.TIME)
        assertEquals(ReportGraph.TABLE to ReportGrouping.CATEGORY, interval.graph to interval.grouping)
        val netPayment = report.copy(graph = ReportGraph.TABLE, balanceType = ReportBalance.NET_PAYMENT).withMode(ReportMode.TIME)
        assertEquals(ReportBalance.PAYMENT, netPayment.balanceType)
        assertEquals(ReportGraph.TABLE, report.copy(graph = ReportGraph.TABLE).withMode(ReportMode.TIME).graph)
    }

    @Test
    fun changingGroupingTakesTheGraphsDefaultSort() {
        val table = report.copy(graph = ReportGraph.TABLE, sortBy = ReportSort.NAME).withGrouping(ReportGrouping.PAYEE)
        assertEquals(ReportGrouping.PAYEE to ReportSort.BUDGET, table.grouping to table.sortBy)
        val odd = report.copy(graph = ReportGraph.AREA, grouping = ReportGrouping.PAYEE).withGrouping(ReportGrouping.ACCOUNT)
        assertEquals(ReportGrouping.INTERVAL, odd.grouping)
        val stray = report.copy(mode = ReportMode.TOTAL, graph = ReportGraph.LINE)
        assertEquals(ReportGraph.LINE, stray.withGraph(ReportGraph.LINE).graph)
        assertEquals(ReportSort.BUDGET, stray.withGrouping(ReportGrouping.PAYEE).sortBy)
    }

    @Test
    fun fitsActualsTrendLine() {
        assertNull(reportTrendLine(listOf(5)))
        assertEquals(1.0 to 3.0, reportTrendLine(listOf(1, 2, 3)))
        val (start, end) = reportTrendLine(listOf(0, 10, 0, 10))!!
        assertEquals(2.0, start, 1e-9)
        assertEquals(8.0, end, 1e-9)
    }

    @Test
    fun keepsGraphsInActualsWords() {
        val shown = report.copy(mode = ReportMode.TIME, graph = ReportGraph.LINE, showTrendLines = true)
        val json = shown.toJson()
        assertEquals("time", json.text("mode"))
        assertEquals("LineGraph", json.text("graphType"))
        assertEquals(shown, CustomReport.fromJson("r", json))
        assertEquals(report, CustomReport.fromJson("r", report.toJson()))
    }
}
