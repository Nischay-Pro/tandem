@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import app.tandemforactual.ui.core.state.ReportKind
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt

private const val RING_HIT_WIDTH = 28f
private const val RING_HIT_SLOP = 10f

internal fun reportSelectionAt(
    kind: ReportKind,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    netWorth: List<NetWorthPoint>,
    axisValues: List<Long>?,
    tap: Offset,
    width: Float,
    height: Float,
    density: Float,
): ReportChartSelection? {
    val inset = 8f * density
    val chartTop = inset
    val chartBottom = height - inset
    val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)
    if (kind == ReportKind.SPENDING_BY_CATEGORY) return categoryRingSelectionAt(categories, tap, width, height, inset, density)
    if (kind == ReportKind.NET_WORTH) {
        return netWorthSelectionAt(netWorth, axisValues, tap, width, chartTop, chartBottom, density)
    }
    if (kind != ReportKind.SPENDING_OVER_TIME && kind != ReportKind.INCOME_AND_SPENDING) return null
    if (monthly.isEmpty()) return null
    if (kind == ReportKind.SPENDING_OVER_TIME) {
        return spendingBarSelectionAt(monthly, axisValues, tap, width, chartBottom, chartHeight, density)
    }
    return incomeAndSpendingSelectionAt(monthly, axisValues, tap, width, chartBottom, chartHeight, density)
}

private fun categoryRingSelectionAt(
    categories: List<CategorySpendingPoint>,
    tap: Offset,
    width: Float,
    height: Float,
    inset: Float,
    density: Float,
): ReportChartSelection? {
    val total = categories.sumOf { it.spendingMinor.coerceAtLeast(0L) }
    if (total <= 0L) return null
    val diameter = minOf(width, height) - inset * 2f
    val centerX = width / 2f
    val centerY = height / 2f
    val dx = tap.x - centerX
    val dy = tap.y - centerY
    val radius = sqrt(dx * dx + dy * dy)
    val ringRadius = diameter / 2f
    val inner = ringRadius - RING_HIT_WIDTH * density / 2f - RING_HIT_SLOP * density
    val outer = ringRadius + RING_HIT_WIDTH * density / 2f + RING_HIT_SLOP * density
    if (radius !in inner..outer) return null
    val degrees = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI + 450.0) % 360.0
    var segmentStart = 0.0
    categories.forEachIndexed { index, point ->
        val amount = point.spendingMinor.coerceAtLeast(0L)
        val sweep = amount.toDouble() * 360.0 / total.toDouble()
        if (sweep > 0.0 && degrees >= segmentStart && degrees < segmentStart + sweep) {
            return ReportChartSelection(index)
        }
        segmentStart += sweep
    }
    return null
}

private fun netWorthSelectionAt(
    netWorth: List<NetWorthPoint>,
    axisValues: List<Long>?,
    tap: Offset,
    width: Float,
    chartTop: Float,
    chartBottom: Float,
    density: Float,
): ReportChartSelection? {
    val points = netWorthPointOffsets(netWorth.map(NetWorthPoint::allAccountsMinor), axisValues, width, chartTop, chartBottom)
    val nearest =
        points.indices.minByOrNull { index ->
            val dx = tap.x - points[index].x
            val dy = tap.y - points[index].y
            dx * dx + dy * dy
        } ?: return null
    val dx = tap.x - points[nearest].x
    val dy = tap.y - points[nearest].y
    val hitRadius = 28f * density
    return if (dx * dx + dy * dy <= hitRadius * hitRadius) ReportChartSelection(nearest) else null
}

private fun spendingBarSelectionAt(
    monthly: List<MonthlyMoneyPoint>,
    axisValues: List<Long>?,
    tap: Offset,
    width: Float,
    chartBottom: Float,
    chartHeight: Float,
    density: Float,
): ReportChartSelection? {
    val values = monthly.map(MonthlyMoneyPoint::spendingMinor)
    val maxValue =
        axisValues?.firstOrNull()?.coerceAtLeast(1L)?.toDouble()
            ?: maxOf(values.maxOrNull() ?: 0L, values.averageLong()).coerceAtLeast(1L).toDouble()
    val slot = width / monthly.size.coerceAtLeast(1)
    val barWidth = reportSpendingBarWidth(slot, density)
    val index = (tap.x / slot).toInt().coerceIn(0, monthly.lastIndex)
    val value = monthly[index].spendingMinor.coerceAtLeast(0L)
    val barHeight = (chartHeight * (value.toDouble() / maxValue).toFloat()).coerceAtLeast(2f)
    val barLeft = index * slot + (slot - barWidth) / 2f
    return if (tap.x in barLeft..(barLeft + barWidth) && tap.y in (chartBottom - barHeight)..chartBottom) {
        ReportChartSelection(index)
    } else {
        null
    }
}

private fun incomeAndSpendingSelectionAt(
    monthly: List<MonthlyMoneyPoint>,
    axisValues: List<Long>?,
    tap: Offset,
    width: Float,
    chartBottom: Float,
    chartHeight: Float,
    density: Float,
): ReportChartSelection? {
    val selectedMax =
        axisValues?.firstOrNull()?.coerceAtLeast(1L)?.toDouble() ?: monthly
            .maxOfOrNull { point -> maxOf(point.incomeMinor, point.spendingMinor) }
            ?.coerceAtLeast(1L)
            ?.toDouble() ?: 1.0
    val slot = width / monthly.size.coerceAtLeast(1)
    val index = (tap.x / slot).toInt().coerceIn(0, monthly.lastIndex)
    val bars = reportIncomeSpendingBars(index, slot, density)
    val barWidth = bars.width
    val point = monthly[index]
    val incomeHeight = (chartHeight * (point.incomeMinor.coerceAtLeast(0L).toDouble() / selectedMax).toFloat()).coerceAtLeast(2f)
    val spendingHeight = (chartHeight * (point.spendingMinor.coerceAtLeast(0L).toDouble() / selectedMax).toFloat()).coerceAtLeast(2f)
    val incomeLeft = bars.incomeLeft
    val spendingLeft = bars.spendingLeft
    return when {
        tap.x in incomeLeft..(incomeLeft + barWidth) && tap.y in (chartBottom - incomeHeight)..chartBottom -> {
            ReportChartSelection(index, income = true)
        }

        tap.x in spendingLeft..(spendingLeft + barWidth) && tap.y in (chartBottom - spendingHeight)..chartBottom -> {
            ReportChartSelection(index, income = false)
        }

        else -> {
            null
        }
    }
}

internal fun reportSelectionAnchor(
    kind: ReportKind,
    selection: ReportChartSelection,
    monthly: List<MonthlyMoneyPoint>,
    netWorth: List<NetWorthPoint>,
    axisValues: List<Long>?,
    width: Float,
    height: Float,
    inset: Float,
    density: Float,
): Offset? {
    val chartBottom = height - inset
    val chartHeight = (chartBottom - inset).coerceAtLeast(1f)
    when (kind) {
        ReportKind.SPENDING_OVER_TIME -> {
            val values = monthly.map(MonthlyMoneyPoint::spendingMinor)
            val value = values.getOrNull(selection.index)?.coerceAtLeast(0L) ?: return null
            val maxValue =
                axisValues?.firstOrNull()?.coerceAtLeast(1L)?.toDouble()
                    ?: maxOf(values.maxOrNull() ?: 0L, values.averageLong()).coerceAtLeast(1L).toDouble()
            val slot = width / values.size.coerceAtLeast(1)
            val barHeight = chartHeight * (value.toDouble() / maxValue).toFloat()
            return Offset(selection.index * slot + slot / 2f, chartBottom - barHeight)
        }

        ReportKind.INCOME_AND_SPENDING -> {
            val point = monthly.getOrNull(selection.index) ?: return null
            val maxValue =
                axisValues?.firstOrNull()?.coerceAtLeast(1L)?.toDouble()
                    ?: (monthly.maxOfOrNull { maxOf(it.incomeMinor, it.spendingMinor) }?.coerceAtLeast(1L)?.toDouble() ?: 1.0)
            val bars = reportIncomeSpendingBars(selection.index, width / monthly.size.coerceAtLeast(1), density)
            val barWidth = bars.width
            val barLeft = if (selection.income) bars.incomeLeft else bars.spendingLeft
            val value = if (selection.income) point.incomeMinor else point.spendingMinor
            val barHeight = chartHeight * (value.coerceAtLeast(0L).toDouble() / maxValue).toFloat()
            return Offset(barLeft + barWidth / 2f, chartBottom - barHeight)
        }

        ReportKind.NET_WORTH -> {
            return netWorthPointOffsets(netWorth.map(NetWorthPoint::allAccountsMinor), axisValues, width, inset, chartBottom)
                .getOrNull(selection.index)
        }

        else -> {
            return null
        }
    }
}

/** The month under [x] while a finger drags along a time chart, taking income or spending by whichever bar is nearer. */
internal fun reportScrubSelectionAt(
    kind: ReportKind,
    pointCount: Int,
    x: Float,
    width: Float,
    density: Float,
): ReportChartSelection? {
    if (pointCount <= 0 || width <= 0f) return null
    val slot = width / pointCount
    val index = (x / slot).toInt().coerceIn(0, pointCount - 1)
    return when (kind) {
        ReportKind.SPENDING_OVER_TIME, ReportKind.NET_WORTH -> {
            ReportChartSelection(index)
        }

        ReportKind.INCOME_AND_SPENDING -> {
            val bars = reportIncomeSpendingBars(index, slot, density)
            ReportChartSelection(index, income = x < (bars.incomeLeft + bars.width + bars.spendingLeft) / 2f)
        }

        ReportKind.SPENDING_BY_CATEGORY, ReportKind.BUDGETED_AND_SPENT -> {
            null
        }
    }
}
