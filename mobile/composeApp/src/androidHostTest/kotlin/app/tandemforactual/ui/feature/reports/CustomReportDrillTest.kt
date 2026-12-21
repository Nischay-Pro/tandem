package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.BroadcastFrameClock
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.data.planning.ReportSpecialRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher

class CustomReportDrillTest {
    @Test
    fun everyRowOpensItsTransactions() {
        assertEquals(ReportDrill(ReportGrouping.CATEGORY, "c1"), reportDrill(ReportGrouping.CATEGORY, ReportRow("c1", -500, 2)))
        assertEquals(ReportDrill(ReportGrouping.INTERVAL, "2026-11"), reportDrill(ReportGrouping.INTERVAL, ReportRow("2026-11", -500, 2)))
        assertEquals(
            ReportDrill(ReportGrouping.TAG, "tag-group:t1", tags = listOf("trip")),
            reportDrill(ReportGrouping.TAG, ReportRow("tag-group:t1", -500, 2, tags = listOf("trip"))),
        )
        assertEquals(
            ReportDrill(ReportGrouping.CATEGORY, null, ReportSpecialRow.TRANSFERS),
            reportDrill(ReportGrouping.CATEGORY, ReportRow(null, -500, 2, special = ReportSpecialRow.TRANSFERS)),
        )
    }

    @Test
    fun aNewPickGrowsFromFlatWhileTheOldOneShrinksFromWhereItWas() {
        val pick = DonutPick(1 to 0)
        assertEquals(1f, pick.emphasis(1 to 0))
        assertEquals(0f, pick.emphasis(1 to 1))
        pick.move(1 to 2, CoroutineScope(StandardTestDispatcher()), snap())
        assertEquals(1 to 2, pick.picked)
        assertEquals(0f, pick.emphasis(1 to 2))
        assertEquals(1f, pick.emphasis(1 to 0))
        assertEquals(0f, pick.emphasis(0 to 0))
    }

    @Test
    fun quickTapsLetEverySliceShrinkFromWhereItWasWithoutJumping() {
        val clock = BroadcastFrameClock()
        val scope = CoroutineScope(Dispatchers.Unconfined + clock)
        val spec = tween<Float>(STEP_MILLIS * 2, easing = LinearEasing)
        val first = 1 to 0
        val second = 1 to 1
        val third = 1 to 2
        val pick = DonutPick(first)

        pick.move(second, scope, spec)
        clock.sendFrame(0L)
        clock.sendFrame(STEP_NANOS)
        assertEquals(listOf(0.5f, 0.5f), listOf(first, second).map(pick::emphasis))

        pick.move(third, scope, spec)
        assertEquals(listOf(0.5f, 0.5f, 0f), listOf(first, second, third).map(pick::emphasis))
        clock.sendFrame(STEP_NANOS)
        clock.sendFrame(STEP_NANOS * 2)
        assertEquals(listOf(0f, 0.25f, 0.5f), listOf(first, second, third).map(pick::emphasis))

        pick.move(second, scope, spec)
        assertEquals(listOf(0.25f, 0.5f), listOf(second, third).map(pick::emphasis))
        clock.sendFrame(STEP_NANOS * 2)
        clock.sendFrame(STEP_NANOS * 4)
        assertEquals(listOf(0f, 1f, 0f), listOf(first, second, third).map(pick::emphasis))
        assertEquals(second, pick.picked)
    }

    private companion object {
        const val STEP_MILLIS = 100
        const val STEP_NANOS = 100_000_000L
    }
}
