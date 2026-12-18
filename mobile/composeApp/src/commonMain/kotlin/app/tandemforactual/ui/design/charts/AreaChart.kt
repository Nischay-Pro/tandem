@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TABULAR_NUMERALS_STYLE
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.chart_show_lowest_point
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/**
 * A single-series line with a soft fill resting on zero, drawn left to right when it appears. Touching or dragging
 * sideways reports the nearest point through [onScrub], and lifting reports null, so the caller can show that point's value.
 * With [valueLabel] the highest and lowest values get labelled guides and the low point a dot that stays selected when tapped;
 * with [pointLabel] every point but a zero one is labelled, above the line or below it when negative;
 * [edgeLabels] names the first and last points under the chart. Labels are measured again whenever their text changes,
 * so hiding amounts updates them at once.
 */
@Composable
internal fun AreaChart(
    values: List<Long>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    selected: Int? = null,
    accessibilityInitialSelection: Int = values.lastIndex,
    accessibilityPointDescription: (Int) -> String,
    valueLabel: ((Long) -> String)? = null,
    pointLabel: ((Long) -> String)? = null,
    edgeLabels: Pair<String, String>? = null,
    onScrub: (Int?) -> Unit = {},
) {
    val palette = tandemPalette
    val reveal = remember(values) { Animatable(0f) }
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(values) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, TandemMotion.CHART_REVEAL_MILLIS)) }
    val scrub = rememberUpdatedState(onScrub)
    val measurer = rememberTextMeasurer()
    val labelStyle = areaChartValueLabelStyle(palette.muted)
    val guideTexts = valueLabel?.let { label -> values.map(label) }
    val guides =
        valueLabel?.let { label ->
            remember(values, guideTexts, labelStyle) { areaChartGuides(values, label, measurer, labelStyle) }
        }
    val layout = remember { AreaChartLayout() }
    layout.points =
        pointLabel
            ?.let { label -> values.map { v -> if (v == 0L) null else label(v) } }
            ?.let { texts -> remember(texts, labelStyle) { texts.map { text -> text?.let { measurer.measure(it, labelStyle) } } } }
            .orEmpty()
    val density = LocalDensity.current.density
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .areaChartAccessibility(
                    values,
                    description,
                    selected ?: accessibilityInitialSelection,
                    accessibilityPointDescription,
                    guides?.lowIndex,
                    stringResource(Res.string.chart_show_lowest_point),
                    scrub,
                ).chartScrubbing(
                    values.size,
                    onScrub = { at ->
                        layout.touch = at
                        scrub.value(areaChartIndexAt(at.x, layout.width, values.size))
                    },
                    onEnd = { end ->
                        scrub.value(guides?.lowIndex?.takeIf { end == ChartScrubEnd.TAP && layout.touchesLowPoint(density) })
                    },
                ),
        ) {
            if (values.isEmpty()) return@Canvas
            drawAreaChart(values, reveal.value, selected, guides, layout, palette)
        }
        edgeLabels?.let { (start, end) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Text(start, Modifier.weight(1f), color = palette.muted, style = TandemTextStyles.caption)
                Text(end, Modifier.weight(1f), color = palette.muted, style = TandemTextStyles.caption, textAlign = TextAlign.End)
            }
        }
    }
}

/** The chart's description, the selected point's value, adjusting between points, and a jump to the lowest one. */
internal fun Modifier.areaChartAccessibility(
    values: List<Long>,
    description: String,
    selection: Int,
    pointDescription: (Int) -> String,
    lowIndex: Int?,
    showLowestLabel: String,
    scrub: State<(Int?) -> Unit>,
): Modifier {
    val lastIndex = values.lastIndex
    val accessibleSelection = selection.coerceIn(0, lastIndex.coerceAtLeast(0))
    return semantics {
        contentDescription = description
        if (values.isNotEmpty()) {
            stateDescription = pointDescription(accessibleSelection)
            if (values.size > 1) {
                progressBarRangeInfo =
                    ProgressBarRangeInfo(
                        current = accessibleSelection.toFloat(),
                        range = 0f..lastIndex.toFloat(),
                        steps = values.size - 2,
                    )
                setProgress { value ->
                    scrub.value(value.roundToInt().coerceIn(0, lastIndex))
                    true
                }
            }
            lowIndex?.let { low ->
                customActions =
                    listOf(
                        CustomAccessibilityAction(showLowestLabel) {
                            scrub.value(low)
                            true
                        },
                    )
            }
        }
    }.onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown || values.size < 2) {
            false
        } else {
            val next =
                when (event.key) {
                    Key.DirectionLeft, Key.DirectionDown -> accessibleSelection - 1
                    Key.DirectionRight, Key.DirectionUp -> accessibleSelection + 1
                    else -> return@onKeyEvent false
                }
            scrub.value(next.coerceIn(0, lastIndex))
            true
        }
    }.then(if (values.isNotEmpty()) Modifier.focusable() else Modifier)
}

/** The chart's last drawn width and low point, and the last touch, so a tap near the low point can keep it selected. */
private class AreaChartLayout {
    var width = 0f
    var lowCenter = Offset.Unspecified
    var touch = Offset.Unspecified
    var points: List<TextLayoutResult?> = emptyList()

    fun touchesLowPoint(density: Float): Boolean =
        lowCenter.isSpecified && touch.isSpecified && (touch - lowCenter).getDistance() <= LOW_POINT_HIT_RADIUS.value * density
}

private val LOW_POINT_HIT_RADIUS = 24.dp
private val LABEL_GAP = 4.dp

/** The high and low labels show amounts, so their figures are of equal width. */
@Composable
internal fun areaChartValueLabelStyle(color: Color): TextStyle = TandemTextStyles.caption.merge(TABULAR_NUMERALS_STYLE).copy(color = color)

/** The labelled highest and lowest points; the high label is left out when every value is the same. */
private class AreaChartGuides(
    val lowIndex: Int,
    val highIndex: Int,
    val low: TextLayoutResult,
    val high: TextLayoutResult?,
)

private fun areaChartGuides(
    values: List<Long>,
    label: (Long) -> String,
    measurer: TextMeasurer,
    style: TextStyle,
): AreaChartGuides? {
    val lowIndex = values.indices.minByOrNull { values[it] } ?: return null
    val highIndex = values.indices.maxBy { values[it] }
    val high = if (values[highIndex] == values[lowIndex]) null else measurer.measure(label(values[highIndex]), style, maxLines = 1)
    return AreaChartGuides(lowIndex, highIndex, measurer.measure(label(values[lowIndex]), style, maxLines = 1), high)
}

private fun DrawScope.drawAreaChart(
    values: List<Long>,
    revealFraction: Float,
    selected: Int?,
    guides: AreaChartGuides?,
    layout: AreaChartLayout,
    palette: TandemPalette,
) {
    val range = areaChartRange(values)
    val pointSpace = layout.points.maxOfOrNull { it?.size?.height ?: 0 }?.let { it + LABEL_GAP.toPx() } ?: 0f
    val labelSpace = guides?.let { it.low.size.height + LABEL_GAP.toPx() } ?: pointSpace
    val top = 8.dp.toPx() + labelSpace
    val bottom = size.height - 4.dp.toPx() - labelSpace
    val zeroY = areaChartY(0L, range, top, bottom)
    val hasNegatives = range.first < 0L

    fun point(i: Int) = Offset(areaChartX(i, values.size, size.width), areaChartY(values[i], range, top, bottom))
    layout.width = size.width
    layout.lowCenter = guides?.let { point(it.lowIndex) } ?: Offset.Unspecified
    val points = values.indices.map(::point)
    val line = areaChartLinePath(points)
    val fill = areaChartFillPath(points, zeroY)
    val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    if (hasNegatives) drawLine(palette.border, Offset(0f, zeroY), Offset(size.width, zeroY), 1.dp.toPx())
    guides?.let { drawAreaChartGuides(it, point(it.lowIndex), point(it.highIndex), revealFraction, palette) }
    clipRect(right = size.width * revealFraction) {
        drawAreaChartZones(line, fill, AreaChartBounds(top, bottom, zeroY, hasNegatives), stroke, palette)
    }
    drawAreaChartPointLabels(layout.points, values, ::point, revealFraction)
    guides?.let { guide ->
        val low = point(guide.lowIndex)
        if (low.x <= size.width * revealFraction) drawAreaChartDot(low, values[guide.lowIndex], 3.dp.toPx(), palette)
    }
    selected?.takeIf { it in values.indices }?.let { i ->
        val p = point(i)
        drawScrubLine(p.x, palette.muted)
        drawAreaChartDot(p, values[i], 4.dp.toPx(), palette)
    }
}

private fun areaChartLinePath(points: List<Offset>): Path =
    Path().apply { points.forEachIndexed { i, point -> if (i == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) } }

private fun areaChartFillPath(
    points: List<Offset>,
    zeroY: Float,
): Path =
    Path().apply {
        moveTo(points.first().x, zeroY)
        points.forEach { lineTo(it.x, it.y) }
        lineTo(points.last().x, zeroY)
        close()
    }

private class AreaChartBounds(
    val top: Float,
    val bottom: Float,
    val zeroY: Float,
    val hasNegatives: Boolean,
)

private fun DrawScope.drawAreaChartZones(
    line: Path,
    fill: Path,
    bounds: AreaChartBounds,
    stroke: Stroke,
    palette: TandemPalette,
) {
    val zeroY = bounds.zeroY
    if (zeroY > bounds.top) {
        clipRect(bottom = if (bounds.hasNegatives) zeroY else size.height) {
            drawPath(
                fill,
                Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.28f), palette.accent.copy(alpha = 0f)), bounds.top, zeroY),
            )
            drawPath(line, palette.accent, style = stroke)
        }
    }
    if (bounds.hasNegatives && bounds.bottom > zeroY) {
        clipRect(top = zeroY) {
            drawPath(
                fill,
                Brush.verticalGradient(
                    listOf(palette.negative.copy(alpha = 0f), palette.negative.copy(alpha = 0.28f)),
                    zeroY,
                    bounds.bottom,
                ),
            )
            drawPath(line, palette.negative, style = stroke)
        }
    }
}

private fun DrawScope.drawAreaChartDot(
    center: Offset,
    value: Long,
    radius: Float,
    palette: TandemPalette,
) {
    drawCircle(palette.background, radius + 2.dp.toPx(), center)
    drawCircle(if (value < 0L) palette.negative else palette.accent, radius, center)
}

/** Faint dashed lines at the highest and lowest values, each labelled beside its point, fading in with the line. */
private fun DrawScope.drawAreaChartGuides(
    guides: AreaChartGuides,
    low: Offset,
    high: Offset,
    alpha: Float,
    palette: TandemPalette,
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
    val gap = LABEL_GAP.toPx()
    val guideColor = palette.muted.copy(alpha = 0.5f * alpha)
    drawLine(guideColor, Offset(0f, low.y), Offset(size.width, low.y), 1.dp.toPx(), pathEffect = dash)
    val lowSize = guides.low.size
    val lowX = areaChartLabelX(low.x, lowSize.width.toFloat(), size.width)
    drawText(guides.low, topLeft = Offset(lowX, low.y + gap), alpha = alpha)
    guides.high?.let { label ->
        drawLine(guideColor, Offset(0f, high.y), Offset(size.width, high.y), 1.dp.toPx(), pathEffect = dash)
        val highSize = label.size
        val highX = areaChartLabelX(high.x, highSize.width.toFloat(), size.width)
        drawText(label, topLeft = Offset(highX, high.y - gap - label.size.height), alpha = alpha)
    }
}

/** Each point's label centred over it, or under it when the value is negative, fading in with the line. */
private fun DrawScope.drawAreaChartPointLabels(
    labels: List<TextLayoutResult?>,
    values: List<Long>,
    point: (Int) -> Offset,
    alpha: Float,
) {
    val gap = LABEL_GAP.toPx()
    labels.forEachIndexed { i, label ->
        if (label == null) return@forEachIndexed
        val at = point(i)
        val x = areaChartLabelX(at.x, label.size.width.toFloat(), size.width)
        val y = if (values[i] < 0L) at.y + gap else at.y - gap - label.size.height
        drawText(label, topLeft = Offset(x, y), alpha = alpha)
    }
}
