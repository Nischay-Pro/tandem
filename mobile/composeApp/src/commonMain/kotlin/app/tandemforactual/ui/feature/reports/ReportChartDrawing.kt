@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.FULL_TURN_DEGREES
import app.tandemforactual.ui.core.OTHER_CATEGORY_CHART_ID
import app.tandemforactual.ui.core.RING_START_DEGREES
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemShapes

private class ReportChartFrame(
    val inset: Float,
    val chartTop: Float,
    val chartBottom: Float,
    val chartHeight: Float,
)

private fun Density.reportChartFrame(size: Size): ReportChartFrame {
    val inset = ReportChartInset.toPx()
    val chartBottom = size.height - inset
    return ReportChartFrame(inset, inset, chartBottom, (chartBottom - inset).coerceAtLeast(1f))
}

/** The net worth line and its fill, which only change with the data and the chart's size. */
internal class NetWorthPaths(
    val points: List<Offset>,
    val baseline: Float,
    val crossesZero: Boolean,
    val line: Path,
    val fill: Path,
)

/** Chart geometry kept between animation frames, plus a path reused for each striped bar. */
internal class ReportDrawCache(
    val netWorth: NetWorthPaths?,
    val scratch: Path = Path(),
)

internal fun CacheDrawScope.reportDrawCache(
    kind: ReportKind,
    data: ReportDataBundle,
    axisValues: List<Long>?,
) = ReportDrawCache(if (kind == ReportKind.NET_WORTH) netWorthPaths(data, axisValues, size, reportChartFrame(size)) else null)

private fun netWorthPaths(
    data: ReportDataBundle,
    axisValues: List<Long>?,
    size: Size,
    frame: ReportChartFrame,
): NetWorthPaths? {
    val values = data.netWorth.map(NetWorthPoint::allAccountsMinor)
    val points = netWorthPointOffsets(values, axisValues, size.width, frame.chartTop, frame.chartBottom)
    if (points.isEmpty()) return null
    val (minimum, maximum) = netWorthScale(values, axisValues)
    val baseline = reportZeroY(minimum, maximum, frame.chartTop, frame.chartBottom)
    val line =
        Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
    val fill =
        Path().apply {
            moveTo(points.first().x, baseline)
            points.forEach { lineTo(it.x, it.y) }
            lineTo(points.last().x, baseline)
            close()
        }
    return NetWorthPaths(points, baseline, minimum < 0.0 && maximum > 0.0, line, fill)
}

internal fun DrawScope.drawReport(
    kind: ReportKind,
    data: ReportDataBundle,
    monthly: List<MonthlyMoneyPoint>,
    chartCategories: List<CategorySpendingPoint>,
    selection: ReportChartSelection?,
    axisValues: List<Long>?,
    showMonthlyGuides: Boolean,
    palette: TandemPalette,
    reveal: Float = 1f,
    cache: ReportDrawCache? = null,
) {
    val frame = reportChartFrame(size)
    val inset = frame.inset
    val netWorth = { if (cache != null) cache.netWorth else netWorthPaths(data, axisValues, size, frame) }
    if (showMonthlyGuides) {
        val guideCount = axisValues?.size?.coerceAtLeast(2) ?: 5
        for (tick in 0 until guideCount) {
            val y = frame.chartTop + frame.chartHeight * tick / (guideCount - 1).toFloat()
            drawLine(palette.border, Offset(inset, y), Offset(size.width - inset, y), 1.dp.toPx())
        }
    }
    when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> drawCategoryRing(chartCategories, selection, frame, palette, reveal)
        ReportKind.SPENDING_OVER_TIME -> drawSpendingBars(monthly, data.currentPeriod, selection, axisValues, frame, palette, reveal)
        ReportKind.INCOME_AND_SPENDING -> drawIncomeAndSpendingBars(monthly, selection, axisValues, frame, palette, reveal, cache?.scratch)
        ReportKind.BUDGETED_AND_SPENT -> Unit
        ReportKind.NET_WORTH -> drawNetWorthLine(netWorth(), selection, frame, palette, reveal)
    }
}

private fun DrawScope.drawCategoryRing(
    chartCategories: List<CategorySpendingPoint>,
    selection: ReportChartSelection?,
    frame: ReportChartFrame,
    palette: TandemPalette,
    reveal: Float,
) {
    val inset = frame.inset
    val sweepScale = TandemMotion.movementEasing.transform(reveal)
    val values = chartCategories.map { it.spendingMinor.coerceAtLeast(0L) }
    val total = values.sum()
    val diameter = minOf(size.width, size.height) - inset * 2
    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
    if (total <= 0L) {
        drawArc(
            palette.border,
            RING_START_DEGREES,
            FULL_TURN_DEGREES,
            false,
            topLeft,
            Size(diameter, diameter),
            style = Stroke(26.dp.toPx()),
        )
        return
    }
    var startAngle = RING_START_DEGREES
    values.forEachIndexed { index, value ->
        val sweep = value.toDouble().div(total).toFloat() * FULL_TURN_DEGREES * sweepScale
        if (sweep <= 0f) return@forEachIndexed
        drawArc(
            color =
                if (selection == null || selection.index == index) {
                    categorySliceColor(index, chartCategories[index].categoryId == OTHER_CATEGORY_CHART_ID, palette)
                } else {
                    palette.muted.copy(alpha = 0.3f + (index % 4) * 0.13f)
                },
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = Size(diameter, diameter),
            style = Stroke(width = 28.dp.toPx(), cap = StrokeCap.Butt),
        )
        startAngle += sweep
    }
}

/** A distinct colour for each named slice, up to the eight the ring can show, with Other always muted. */
internal fun categorySliceColor(
    index: Int,
    isOther: Boolean,
    palette: TandemPalette,
): Color = if (isOther) palette.muted else palette.categories[index.mod(palette.categories.size)]

/** Spending bars are striped so they stay apart from income bars without relying on colour. */
internal fun DrawScope.drawHatchedRoundRect(
    color: Color,
    topLeft: Offset,
    size: Size,
    cornerRadius: CornerRadius,
    outline: Path = Path(),
) {
    drawRoundRect(color.copy(alpha = 0.3f), topLeft, size, cornerRadius)
    outline.reset()
    outline.addRoundRect(RoundRect(Rect(topLeft, size), cornerRadius))
    val step = 5.dp.toPx()
    clipPath(outline) {
        var x = topLeft.x - size.height
        while (x < topLeft.x + size.width) {
            drawLine(color, Offset(x, topLeft.y + size.height), Offset(x + size.height, topLeft.y), 1.5.dp.toPx())
            x += step
        }
    }
    drawRoundRect(color, topLeft, size, cornerRadius, style = Stroke(1.dp.toPx()))
}

private fun DrawScope.drawSpendingBars(
    monthly: List<MonthlyMoneyPoint>,
    currentPeriod: String,
    selection: ReportChartSelection?,
    axisValues: List<Long>?,
    frame: ReportChartFrame,
    palette: TandemPalette,
    reveal: Float,
) {
    val values = monthly.map(MonthlyMoneyPoint::spendingMinor)
    val maxValue =
        axisValues?.firstOrNull()?.coerceAtLeast(1L)?.toDouble()
            ?: maxOf(values.maxOrNull() ?: 0L, values.averageLong()).coerceAtLeast(1L).toDouble()
    val barSlot = size.width / values.size.coerceAtLeast(1)
    val barWidth = reportSpendingBarWidth(barSlot, density)
    values.forEachIndexed { index, value ->
        val grown = reportBarReveal(reveal, index, values.size)
        if (grown <= 0f) return@forEachIndexed
        val barHeight = frame.chartHeight * (value.coerceAtLeast(0L).toDouble() / maxValue).toFloat() * grown
        val barColor =
            if (selection?.let { it.index == index && !it.income } != false) {
                palette.negative
            } else {
                palette.outline
            }
        drawRoundRect(
            barColor,
            Offset(index * barSlot + (barSlot - barWidth) / 2f, frame.chartBottom - barHeight),
            Size(barWidth, barHeight.coerceAtLeast(2f)),
            CornerRadius(TandemShapes.small.toPx()),
        )
    }
    val average = monthlySpendingAverage(monthly, currentPeriod)?.averageMinor?.coerceAtLeast(0L)?.toDouble() ?: return
    val averageY = frame.chartBottom - frame.chartHeight * (average / maxValue).toFloat()
    val reference = palette.chartReference
    drawReferenceLine(reference.copy(alpha = reference.alpha * reveal), averageY, frame.inset, size.width - frame.inset)
}

/** The colour of reference lines such as an average, kept apart from the status colours. */
internal val TandemPalette.chartReference: Color get() = text.copy(alpha = 0.72f)

/** A dashed horizontal line marking a reference value such as the average. */
internal fun DrawScope.drawReferenceLine(
    color: Color,
    y: Float,
    startX: Float,
    endX: Float,
) {
    val dash = 4.dp.toPx()
    drawLine(
        color,
        Offset(startX, y),
        Offset(endX, y),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
    )
}

private fun DrawScope.drawIncomeAndSpendingBars(
    monthly: List<MonthlyMoneyPoint>,
    selection: ReportChartSelection?,
    axisValues: List<Long>?,
    frame: ReportChartFrame,
    palette: TandemPalette,
    reveal: Float,
    scratch: Path?,
) {
    val outline = scratch ?: Path()
    val chartBottom = frame.chartBottom
    val maxValue =
        axisValues?.firstOrNull()?.coerceAtLeast(1L)?.toDouble() ?: (
            monthly
                .maxOfOrNull { maxOf(it.incomeMinor, it.spendingMinor) }
                ?.coerceAtLeast(1L)
                ?.toDouble() ?: 1.0
        )
    val slot = size.width / monthly.size.coerceAtLeast(1)
    monthly.forEachIndexed { index, value ->
        val grown = reportBarReveal(reveal, index, monthly.size)
        if (grown <= 0f) return@forEachIndexed
        val bars = reportIncomeSpendingBars(index, slot, density)
        val incomeHeight = frame.chartHeight * (value.incomeMinor.coerceAtLeast(0L).toDouble() / maxValue).toFloat() * grown
        val spendingHeight = frame.chartHeight * (value.spendingMinor.coerceAtLeast(0L).toDouble() / maxValue).toFloat() * grown
        val incomeSelected = selection?.let { it.index == index && it.income } != false
        val spendingSelected = selection?.let { it.index == index && !it.income } != false
        drawRoundRect(
            if (incomeSelected) palette.positive else palette.outline,
            Offset(bars.incomeLeft, chartBottom - incomeHeight),
            Size(bars.width, incomeHeight.coerceAtLeast(2f)),
            CornerRadius(TandemShapes.small.toPx()),
        )
        drawHatchedRoundRect(
            if (spendingSelected) palette.negative else palette.outline,
            Offset(bars.spendingLeft, chartBottom - spendingHeight),
            Size(bars.width, spendingHeight.coerceAtLeast(2f)),
            CornerRadius(TandemShapes.small.toPx()),
            outline,
        )
    }
}

private fun DrawScope.drawNetWorthLine(
    paths: NetWorthPaths?,
    selection: ReportChartSelection?,
    frame: ReportChartFrame,
    palette: TandemPalette,
    reveal: Float,
) {
    if (paths == null) return
    if (paths.crossesZero) {
        drawLine(
            palette.muted.copy(alpha = 0.6f),
            Offset(frame.inset, paths.baseline),
            Offset(size.width - frame.inset, paths.baseline),
            1.dp.toPx(),
        )
    }
    val revealRight = size.width * TandemMotion.movementEasing.transform(reveal)
    clipRect(right = revealRight) {
        drawPath(paths.fill, palette.accent.copy(alpha = 0.18f))
        drawPath(paths.line, palette.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    paths.points.forEachIndexed { index, point ->
        if (point.x > revealRight) return@forEachIndexed
        val isSelected = selection?.index == index
        drawCircle(palette.accent, if (isSelected) 7.dp.toPx() else 4.dp.toPx(), point)
    }
}
