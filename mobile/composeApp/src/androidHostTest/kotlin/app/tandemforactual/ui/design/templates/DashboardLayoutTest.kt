package app.tandemforactual.ui.design.templates

import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.WindowWidthClass
import app.tandemforactual.ui.feature.reports.reportVisibleMonths
import kotlin.test.Test
import kotlin.test.assertEquals

class DashboardLayoutTest {
    @Test
    fun phonesAndMediumWindowsKeepOneColumn() {
        assertEquals(1, dashboardColumnCount(WindowWidthClass.COMPACT, 371.dp, 16.dp))
        assertEquals(1, dashboardColumnCount(WindowWidthClass.MEDIUM, 760.dp, 16.dp))
    }

    @Test
    fun columnsGrowWithTheWindowClassAndTheRoomLeft() {
        assertEquals(2, dashboardColumnCount(WindowWidthClass.EXPANDED, 720.dp, 16.dp))
        assertEquals(3, dashboardColumnCount(WindowWidthClass.LARGE, 1_080.dp, 16.dp))
        assertEquals(3, dashboardColumnCount(WindowWidthClass.EXTRA_LARGE, 1_480.dp, 16.dp))
    }

    @Test
    fun aNarrowPaneOnAWideWindowStaysOneColumn() {
        assertEquals(1, dashboardColumnCount(WindowWidthClass.LARGE, 380.dp, 16.dp))
        assertEquals(2, dashboardColumnCount(WindowWidthClass.LARGE, 700.dp, 16.dp))
    }

    @Test
    fun widerDashboardsCentreAtTheirOwnWidth() {
        assertEquals(20.dp, dashboardPadding(760.dp, 20.dp, 1))
        assertEquals((1_520.dp - TandemLayout.dashboardContentWidth) / 2, dashboardPadding(1_520.dp, 20.dp, 3))
        assertEquals((1_520.dp - TandemLayout.readableContentWidth) / 2, dashboardPadding(1_520.dp, 20.dp, 1))
    }

    @Test
    fun cardsFillTheShortestLaneLeftToRight() {
        val heights = listOf(300, 200, 100, 120, 100)
        val slots = slots(heights, List(5) { false }, lanes = 2)

        assertEquals(
            listOf(DashboardSlot(0, 0, 2), DashboardSlot(1, 0, 2), DashboardSlot(1, 210, 2), DashboardSlot(0, 310, 2)),
            slots.take(4),
        )
        assertEquals(DashboardSlot(1, 320, 2), slots[4])
        assertEquals(430, dashboardHeight(slots, heights))
    }

    @Test
    fun nearlyEvenLanesKeepReadingOrderLeftToRight() {
        val slots = slots(listOf(100, 95, 50, 50), List(4) { false }, lanes = 2)

        assertEquals(DashboardSlot(0, 110, 2), slots[2])
        assertEquals(DashboardSlot(1, 105, 2), slots[3])
    }

    @Test
    fun fullWidthCardsStartBelowEverythingBeforeThem() {
        val slots = slots(listOf(40, 300, 100, 60, 80, 70), listOf(true, false, false, true, false, false), lanes = 2)

        assertEquals(DashboardSlot(0, 0), slots[0])
        assertEquals(DashboardSlot(0, 50, 2), slots[1])
        assertEquals(DashboardSlot(1, 50, 2), slots[2])
        assertEquals(DashboardSlot(0, 360), slots[3])
        assertEquals(DashboardSlot(0, 430, 2), slots[4])
        assertEquals(DashboardSlot(1, 430, 2), slots[5])
    }

    @Test
    fun aCardWithNoPartnerSpansTheWholeRow() {
        val lone = slots(listOf(40, 200, 60), listOf(true, false, true), lanes = 2)
        assertEquals(DashboardSlot(0, 50), lone[1])

        val last = slots(listOf(100, 95, 80), List(3) { false }, lanes = 2)
        assertEquals(DashboardSlot(0, 110), last[2])
    }

    @Test
    fun fewerCardsThanLanesShareTheWidth() {
        val measured = mutableListOf<Int>()
        val slots =
            dashboardSlots(List(2) { false }, lanes = 3, gap = 10) { _, lanes ->
                measured += lanes
                100
            }

        assertEquals(listOf(2, 2), measured)
        assertEquals(listOf(DashboardSlot(0, 0, 2), DashboardSlot(1, 0, 2)), slots)
        assertEquals(295, dashboardLaneWidth(600, 2, 10))
        assertEquals(0, dashboardLaneWidth(10, 3, 10))
    }

    @Test
    fun aLevelRowWithTwoCardsLeftInThreeLanesSplitsInHalf() {
        val slots = slots(listOf(100, 100, 100, 50, 50), List(5) { false }, lanes = 3)

        assertEquals(DashboardSlot(0, 110, 2), slots[3])
        assertEquals(DashboardSlot(1, 110, 2), slots[4])
    }

    @Test
    fun emptyCardsTakeNoSpace() {
        val slots = slots(listOf(0, 100), listOf(true, false), lanes = 3)

        assertEquals(DashboardSlot(0, 0), slots[1])
    }

    @Test
    fun reportChartsShowMoreMonthsAsTheyWiden() {
        assertEquals(6, reportVisibleMonths(280.dp))
        assertEquals(8, reportVisibleMonths(540.dp))
        assertEquals(12, reportVisibleMonths(800.dp))
        assertEquals(24, reportVisibleMonths(4_000.dp))
    }

    private fun slots(
        heights: List<Int>,
        fullWidth: List<Boolean>,
        lanes: Int,
    ): List<DashboardSlot> = dashboardSlots(fullWidth, lanes, gap = 10) { index, _ -> heights[index] }
}
