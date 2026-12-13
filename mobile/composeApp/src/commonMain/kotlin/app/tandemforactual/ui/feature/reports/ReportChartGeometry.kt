package app.tandemforactual.ui.feature.reports

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion

internal val ReportChartInset = 8.dp
internal val ReportMonthSlotWidth = 64.dp
internal val ReportMaxBarWidth = 28.dp
internal const val REPORT_MIN_VISIBLE_MONTHS = 6
internal const val REPORT_MAX_VISIBLE_MONTHS = 24
private const val REPORT_BAR_STAGGER = 0.4f
private const val SLOT_CENTER = 0.5f
private const val MAX_BAR_SLOT_SHARE = 0.5f

/**
 * How far bar [index] of [count] has grown when the chart is [reveal] of the way in: each bar starts a little after
 * the one before it and settles on the emphasized curve, so the bars rise left to right as a wave.
 */
internal fun reportBarReveal(
    reveal: Float,
    index: Int,
    count: Int,
): Float {
    val start = if (count <= 1) 0f else REPORT_BAR_STAGGER * index / (count - 1)
    val span = if (count <= 1) 1f else 1f - REPORT_BAR_STAGGER
    return TandemMotion.emphasizedEasing.transform(((reveal - start) / span).coerceIn(0f, 1f))
}

/** Months that fit the chart at once: six on phones, more history as the chart widens. */
internal fun reportVisibleMonths(viewportWidth: Dp): Int =
    (viewportWidth / ReportMonthSlotWidth).toInt().coerceIn(REPORT_MIN_VISIBLE_MONTHS, REPORT_MAX_VISIBLE_MONTHS)

internal fun reportSlotCenterX(
    index: Int,
    count: Int,
    width: Float,
): Float = width / count.coerceAtLeast(1) * (index + SLOT_CENTER)

internal fun reportValueY(
    value: Double,
    minimum: Double,
    maximum: Double,
    chartTop: Float,
    chartBottom: Float,
): Float {
    val spread = (maximum - minimum).coerceAtLeast(1.0)
    return chartBottom - (chartBottom - chartTop) * ((value - minimum) / spread).toFloat()
}

/** Where zero sits on the chart, pinned to the nearest edge when the range doesn't cross it. */
internal fun reportZeroY(
    minimum: Double,
    maximum: Double,
    chartTop: Float,
    chartBottom: Float,
): Float = reportValueY(0.0.coerceIn(minOf(minimum, maximum), maxOf(minimum, maximum)), minimum, maximum, chartTop, chartBottom)

internal fun netWorthScale(
    values: List<Long>,
    axisValues: List<Long>?,
): Pair<Double, Double> {
    val (observedMin, observedMax) = netWorthValueRange(values)
    return (axisValues?.lastOrNull()?.toDouble() ?: observedMin) to (axisValues?.firstOrNull()?.toDouble() ?: observedMax)
}

internal fun netWorthPointOffsets(
    values: List<Long>,
    axisValues: List<Long>?,
    width: Float,
    chartTop: Float,
    chartBottom: Float,
): List<Offset> {
    if (values.isEmpty()) return emptyList()
    val (minimum, maximum) = netWorthScale(values, axisValues)
    return values.mapIndexed { index, value ->
        Offset(reportSlotCenterX(index, values.size, width), reportValueY(value.toDouble(), minimum, maximum, chartTop, chartBottom))
    }
}

/** The top of a y-axis label so its middle lines up with its gridline, kept inside the axis. */
internal fun reportAxisLabelTop(
    index: Int,
    count: Int,
    height: Float,
    inset: Float,
    labelHeight: Float,
): Float {
    val gridY =
        if (count <= 1) {
            height / 2f
        } else {
            inset + (height - inset * 2f).coerceAtLeast(0f) * index / (count - 1).toFloat()
        }
    return (gridY - labelHeight / 2f).coerceIn(0f, (height - labelHeight).coerceAtLeast(0f))
}

/** A spending bar half its slot wide, but never wider than [ReportMaxBarWidth] so a single month doesn't fill the card. */
internal fun reportSpendingBarWidth(
    slotWidth: Float,
    density: Float,
): Float = minOf(slotWidth * MAX_BAR_SLOT_SHARE, ReportMaxBarWidth.value * density)

/** Where one month's income and spending bars sit: a centred pair, each bar capped like a spending bar. */
internal class ReportBarPair(
    val incomeLeft: Float,
    val spendingLeft: Float,
    val width: Float,
)

internal fun reportIncomeSpendingBars(
    index: Int,
    slotWidth: Float,
    density: Float,
): ReportBarPair {
    val width = minOf(slotWidth * 0.28f, ReportMaxBarWidth.value * density)
    val gap = minOf(slotWidth * 0.08f, width * 0.3f)
    val left = index * slotWidth + (slotWidth - (width * 2f + gap)) / 2f
    return ReportBarPair(left, left + width + gap, width)
}
