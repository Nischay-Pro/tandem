@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/**
 * Several lines over the same points, drawn left to right when they appear, with an optional dashed [marker] at one point.
 * Touching or dragging sideways reports the nearest point through [onScrub], and lifting reports null.
 */
@Composable
internal fun LinesChart(
    lines: List<ChartLine>,
    description: String,
    height: Dp,
    selected: Int?,
    marker: Int?,
    accessibilityPointDescription: (Int) -> String,
    edgeLabels: Pair<String, String>,
    onScrub: (Int?) -> Unit,
    style: LinesChartStyle = DEFAULT_STYLE,
) {
    val palette = tandemPalette
    val count = lines.maxOfOrNull { it.values.size } ?: 0
    val range = remember(lines, style.zeroBased) { linesChartRange(lines.flatMap { line -> line.values.filterNotNull() }, style.zeroBased) }
    val reveal = remember(lines) { Animatable(0f) }
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(lines) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, TandemMotion.CHART_REVEAL_MILLIS)) }
    val scrub = rememberUpdatedState(onScrub)
    val width = remember { FloatArray(1) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .areaChartAccessibility(
                    List(count) { 0L },
                    description,
                    selected ?: (count - 1),
                    accessibilityPointDescription,
                    null,
                    "",
                    scrub,
                ).chartScrubbing(
                    count,
                    onScrub = { at -> scrub.value(areaChartIndexAt(at.x, width[0], count)) },
                    onEnd = { scrub.value(null) },
                ),
        ) {
            width[0] = size.width
            if (count == 0) return@Canvas
            drawLines(lines, range, reveal.value, selected, marker?.let { it to (style.markerColor ?: palette.positive) }, palette)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Text(edgeLabels.first, Modifier.weight(1f), color = palette.muted, style = TandemTextStyles.caption)
            Text(edgeLabels.second, Modifier.weight(1f), color = palette.muted, style = TandemTextStyles.caption, textAlign = TextAlign.End)
        }
        if (style.legend) LinesChartLegend(lines)
    }
}

/** From zero up, as [areaChartRange] draws, or over just the values' own range. */
private fun linesChartRange(
    values: List<Long>,
    zeroBased: Boolean,
): Pair<Long, Long> {
    if (zeroBased) return areaChartRange(values)
    val minimum = values.minOrNull() ?: 0L
    val maximum = values.maxOrNull() ?: 0L
    return if (minimum == maximum) minimum - 1 to maximum + 1 else minimum to maximum
}

/** A short sample of [line] as the legend draws it: solid, or broken when the line is dashed. */
@Composable
internal fun LineSwatch(line: ChartLine) {
    if (line.dashed) {
        Row(horizontalArrangement = Arrangement.spacedBy(SWATCH_GAP)) {
            repeat(2) {
                Box(Modifier.width(SWATCH_DASH).height(SWATCH_THICKNESS).background(line.color, RoundedCornerShape(TandemShapes.pill)))
            }
        }
    } else {
        Box(Modifier.width(SWATCH_WIDTH).height(SWATCH_THICKNESS).background(line.color, RoundedCornerShape(TandemShapes.pill)))
    }
}

/** Names each line in its own colour, a dashed line with a broken swatch. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinesChartLegend(lines: List<ChartLine>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        lines.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                LineSwatch(line)
                Text(line.label, color = tandemPalette.muted, style = TandemTextStyles.caption)
            }
        }
    }
}

private fun DrawScope.drawLines(
    lines: List<ChartLine>,
    range: Pair<Long, Long>,
    revealFraction: Float,
    selected: Int?,
    marker: Pair<Int, Color>?,
    palette: TandemPalette,
) {
    val count = lines.maxOf { it.values.size }
    val top = 8.dp.toPx()
    val bottom = size.height - 4.dp.toPx()

    fun point(
        i: Int,
        value: Long,
    ) = Offset(areaChartX(i, count, size.width), areaChartY(value, range, top, bottom))

    val zeroY = areaChartY(0L, range, top, bottom).coerceIn(0f, size.height)
    if (range.first < 0L && range.second >= 0L) drawLine(palette.border, Offset(0f, zeroY), Offset(size.width, zeroY), 1.dp.toPx())
    marker?.takeIf { (at, _) -> at in 0 until count }?.let { (at, color) -> drawScrubLine(areaChartX(at, count, size.width), color) }
    clipRect(right = size.width * revealFraction) {
        lines.forEach { line ->
            val pattern =
                line.dashes
                    .ifEmpty { DEFAULT_DASHES }
                    .map { it.dp.toPx() }
                    .toFloatArray()
            val stroke =
                Stroke(
                    2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(pattern).takeIf { line.dashed },
                )
            val path = linePath(line.values) { i, value -> point(i, value) }
            val below = line.belowZero
            if (below == null) {
                drawPath(path, line.color, style = stroke)
            } else {
                clipRect(bottom = zeroY) { drawPath(path, line.color, style = stroke) }
                clipRect(top = zeroY) { drawPath(path, below, style = stroke) }
            }
        }
    }
    selected?.takeIf { it in 0 until count }?.let { i ->
        drawScrubLine(areaChartX(i, count, size.width), palette.muted)
        lines.forEach { line ->
            line.values.getOrNull(i)?.let { value ->
                drawCircle(palette.background, 6.dp.toPx(), point(i, value))
                drawCircle(line.belowZero?.takeIf { value < 0L } ?: line.color, 4.dp.toPx(), point(i, value))
            }
        }
    }
}

/** A line through every value, broken where a value is missing. */
private fun linePath(
    values: List<Long?>,
    point: (Int, Long) -> Offset,
): Path =
    Path().apply {
        var drawing = false
        values.forEachIndexed { i, value ->
            if (value == null) {
                drawing = false
            } else {
                val at = point(i, value)
                if (drawing) lineTo(at.x, at.y) else moveTo(at.x, at.y)
                drawing = true
            }
        }
    }

private val DEFAULT_STYLE = LinesChartStyle(zeroBased = true, legend = true, markerColor = null)
private val DEFAULT_DASHES = listOf(5f, 5f)
private val SWATCH_WIDTH = 14.dp
private val SWATCH_DASH = 5.dp
private val SWATCH_GAP = 4.dp
private val SWATCH_THICKNESS = 3.dp
