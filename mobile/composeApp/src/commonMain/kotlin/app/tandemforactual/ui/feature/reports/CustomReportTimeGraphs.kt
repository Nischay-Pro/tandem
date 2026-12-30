@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.reportTrendLine
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.charts.ChartLine
import app.tandemforactual.ui.design.charts.LinesChart
import app.tandemforactual.ui.design.charts.LinesChartStyle
import app.tandemforactual.ui.design.charts.areaChartAccessibility
import app.tandemforactual.ui.design.charts.areaChartValueLabelStyle
import app.tandemforactual.ui.design.charts.chartScrubbing
import app.tandemforactual.ui.design.charts.drawScrubLine
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_total
import app.tandemforactual.ui.generated.resources.reports_chart
import app.tandemforactual.ui.generated.resources.reports_graph_time_hint
import app.tandemforactual.ui.generated.resources.reports_graph_trend_line
import kotlin.math.abs
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.stringResource

/**
 * Actual's stacked bar graph: a bar for each interval with every series stacked in its colour, money in above zero and
 * money out below. Touching or dragging along it reads one interval's figures under the graph.
 */
@Composable
internal fun ReportStackedBarGraph(
    state: AppState,
    series: List<ReportSeries>,
    intervals: List<String>,
    labels: Boolean,
) {
    if (intervals.isEmpty()) return
    val palette = tandemPalette
    val reveal = remember(series) { Animatable(0f) }
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(series) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, TandemMotion.CHART_REVEAL_MILLIS)) }
    var scrub by remember(series) { mutableStateOf<Int?>(null) }
    val focus by animateFloatAsState(if (scrub == null) 0f else 1f, tandemMotionSpec(reduceMotion, TandemMotion.REVEAL_MILLIS))
    val measurer = rememberTextMeasurer()
    val labelStyle = areaChartValueLabelStyle(palette.background)
    val update = rememberUpdatedState<(Int?) -> Unit> { scrub = it }
    val width = remember { FloatArray(1) }
    val description = stringResource(Res.string.reports_chart)
    val shown = series.map { it.shownName() }
    SectionCard(stringResource(Res.string.reports_chart), stringResource(Res.string.reports_graph_time_hint)) {
        SectionCardBody {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(TIME_GRAPH_HEIGHT)
                    .areaChartAccessibility(
                        List(intervals.size) { 0L },
                        description,
                        scrub ?: intervals.lastIndex,
                        { i ->
                            "${intervals[i]}, " +
                                shown.indices.joinToString { "${shown[it]} ${state.maskedCurrency(series[it].values[i])}" }
                        },
                        null,
                        "",
                        update,
                    ).chartScrubbing(
                        intervals.size,
                        onScrub = { at -> update.value(stackedBarIndexAt(at.x, width[0], intervals.size)) },
                        onEnd = { update.value(null) },
                    ),
            ) {
                width[0] = size.width
                val stack = StackedBars(series, intervals.size, size, STACK_TOP_INSET.toPx())
                stack.draw(this, reveal.value, scrub, focus, palette)
                if (labels) stack.label(this, measurer, labelStyle, LABEL_MIN_HEIGHT.toPx(), state::graphLabel)
            }
            IntervalEdges(intervals)
            IntervalBreakdown(state, series, intervals, scrub, stacked = true)
        }
    }
}

/**
 * Actual's line graph: a line for each series over the intervals, with each series' straight trend line dashed in its
 * colour when [report] shows them, and the legend under it when [legend] is on.
 */
@Composable
internal fun ReportLineGraph(
    state: AppState,
    report: CustomReport,
    series: List<ReportSeries>,
    intervals: List<String>,
    legend: Boolean,
) {
    if (intervals.isEmpty()) return
    val trend = stringResource(Res.string.reports_graph_trend_line)
    val shown = series.map { it.shownName() }
    val lines =
        remember(series, shown, report.showTrendLines, trend) {
            series.mapIndexed { i, line -> ChartLine(shown[i], line.values, line.color, dashed = false) } +
                if (report.showTrendLines) series.indices.mapNotNull { series[it].trendLine("${shown[it]} $trend") } else emptyList()
        }
    var scrub by remember(series) { mutableStateOf<Int?>(null) }
    SectionCard(stringResource(Res.string.reports_chart), stringResource(Res.string.reports_graph_time_hint)) {
        SectionCardBody {
            LinesChart(
                lines,
                shown.joinToString(),
                TIME_GRAPH_HEIGHT,
                selected = scrub,
                marker = null,
                accessibilityPointDescription = { i ->
                    "${intervals[i]}, " + shown.indices.joinToString { "${shown[it]} ${state.maskedCurrency(series[it].values[i])}" }
                },
                edgeLabels = intervals.first() to intervals.last(),
                onScrub = { scrub = it },
                style = LinesChartStyle(zeroBased = true, legend = legend, markerColor = null),
            )
            IntervalBreakdown(state, series, intervals, scrub, stacked = false)
        }
    }
}

/** The bar under [x] when [count] bars share [width] in equal slots. */
internal fun stackedBarIndexAt(
    x: Float,
    width: Float,
    count: Int,
): Int = if (width <= 0f || count == 0) 0 else (x / width * count).toInt().coerceIn(0, count - 1)

/** A series' trend line as Actual fits it, dashed and named "[name] trend". */
private fun ReportSeries.trendLine(label: String): ChartLine? {
    val (start, end) = reportTrendLine(values) ?: return null
    val last = values.lastIndex
    val points = values.indices.map { i -> (start + (end - start) * i / last).roundToLong() }
    return ChartLine(label, points, color, dashed = true)
}

@Composable
private fun IntervalEdges(intervals: List<String>) {
    val palette = tandemPalette
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(intervals.first(), Modifier.weight(1f), color = palette.muted, fontSize = TandemTypography.caption)
        Text(intervals.last(), color = palette.muted, fontSize = TandemTypography.caption)
    }
}

/**
 * The touched interval's figures under the graph and their total, folding away when the touch lifts, as Actual's tooltip
 * lists them: a stacked bar's non-zero blocks from the top of the stack down, a line graph's lines from the highest.
 */
@Composable
private fun IntervalBreakdown(
    state: AppState,
    series: List<ReportSeries>,
    intervals: List<String>,
    scrub: Int?,
    stacked: Boolean,
) {
    val palette = tandemPalette
    val last = remember(series) { intArrayOf(0) }
    scrub?.let { last[0] = it }
    val shown = last[0].coerceIn(intervals.indices)
    val items =
        if (stacked) series.filter { it.values[shown] != 0L }.reversed() else series.sortedByDescending { it.values[shown] }
    AnimatedVisibility(scrub != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            Text(intervals[shown], color = palette.text, fontSize = TandemTypography.caption)
            items.forEach { item -> BreakdownRow(item.color, item.shownName(), state.maskedCurrency(item.values[shown]), bold = false) }
            BreakdownRow(null, stringResource(Res.string.home_total), state.maskedCurrency(series.sumOf { it.values[shown] }), bold = true)
        }
    }
}

@Composable
private fun BreakdownRow(
    color: Color?,
    name: String,
    amount: String,
    bold: Boolean,
) {
    val palette = tandemPalette
    val weight = if (bold) FontWeight.SemiBold else FontWeight.Normal
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        if (color == null) Spacer(Modifier.size(SWATCH)) else Box(Modifier.size(SWATCH).background(color, CircleShape))
        Text(
            name,
            Modifier.weight(1f),
            color = if (bold) palette.text else palette.muted,
            fontSize = TandemTypography.caption,
            fontWeight = weight,
        )
        Text(amount, color = palette.text, fontSize = TandemTypography.caption, fontWeight = weight, style = tabularTextStyle)
    }
}

/** Where each series' block sits in each interval's bar: money in stacks up from zero, money out down from it. */
private class StackedBars(
    private val series: List<ReportSeries>,
    count: Int,
    private val area: Size,
    top: Float,
) {
    private val ups = (0 until count).map { i -> series.sumOf { it.values[i].coerceAtLeast(0L) } }
    private val downs = (0 until count).map { i -> series.sumOf { it.values[i].coerceAtMost(0L) } }
    private val high = (ups.maxOrNull() ?: 0L).coerceAtLeast(1L)
    private val low = downs.minOrNull() ?: 0L
    private val scale = (area.height - top) / (high - low).toFloat()
    private val zero = top + high * scale
    val slot = area.width / count
    private val barWidth = (slot * BAR_SHARE).coerceAtMost(MAX_BAR_PX)

    /** Each block as its series, its top-left corner and its size. */
    fun blocks(
        index: Int,
        reveal: Float,
    ): List<Triple<ReportSeries, Offset, Size>> {
        var up = zero
        var down = zero
        val x = slot * index + (slot - barWidth) / 2f
        return series.mapNotNull { item ->
            val value = item.values[index]
            val height = abs(value) * scale * reveal
            when {
                value > 0L -> Triple(item, Offset(x, up - height), Size(barWidth, height)).also { up -= height }
                value < 0L -> Triple(item, Offset(x, down), Size(barWidth, height)).also { down += height }
                else -> null
            }
        }
    }

    fun draw(
        scope: DrawScope,
        reveal: Float,
        selected: Int?,
        focus: Float,
        palette: TandemPalette,
    ) = with(scope) {
        drawLine(palette.border, Offset(0f, zero), Offset(area.width, zero), 1.dp.toPx())
        ups.indices.forEach { index ->
            val alpha = if (index == selected) 1f else 1f - FADE * focus
            blocks(index, reveal).forEach { (item, at, size) -> drawRect(item.color.copy(alpha = alpha), at, size) }
        }
        selected?.let { drawScrubLine(slot * it + slot / 2f, palette.muted) }
    }

    /** Actual's labels: each block taller than [minHeight] shows its figure in its middle. */
    fun label(
        scope: DrawScope,
        measurer: TextMeasurer,
        style: TextStyle,
        minHeight: Float,
        text: (Long) -> String,
    ) = with(scope) {
        ups.indices.forEach { index ->
            blocks(index, 1f).filter { (_, _, size) -> size.height > minHeight }.forEach { (item, at, size) ->
                val layout = measurer.measure(text(item.values[index]), style)
                val corner = Offset(at.x + (size.width - layout.size.width) / 2f, at.y + (size.height - layout.size.height) / 2f)
                drawText(layout, topLeft = corner)
            }
        }
    }

    private companion object {
        const val BAR_SHARE = 0.68f
        const val MAX_BAR_PX = 96f
        const val FADE = 0.6f
    }
}

private val TIME_GRAPH_HEIGHT = 220.dp
private val STACK_TOP_INSET = 8.dp
private val SWATCH = 8.dp
private val LABEL_MIN_HEIGHT = 20.dp
