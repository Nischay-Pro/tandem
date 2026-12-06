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
import androidx.compose.foundation.layout.size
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

/** A shaded range around a [BandChart]'s line, from [low] to [high] at each point; [outlined] edges get a thin line each. */
internal class ChartBand(
    val low: List<Long>,
    val high: List<Long>,
    val outlined: Boolean = false,
)

/**
 * A line with shaded ranges around it, such as a projection with its likely spread, drawn left to right when it appears.
 * Later [bands] sit inside earlier ones and are shaded deeper. Anything below zero turns the negative colour. Touching or
 * dragging sideways reports the nearest point through [onScrub], and lifting reports null.
 */
@Composable
internal fun BandChart(
    line: List<Long>,
    bands: List<ChartBand>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    selected: Int? = null,
    accessibilityPointDescription: (Int) -> String,
    edgeLabels: Pair<String, String>? = null,
    onScrub: (Int?) -> Unit = {},
) {
    val palette = tandemPalette
    val reveal = remember(line) { Animatable(0f) }
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(line) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, TandemMotion.CHART_REVEAL_MILLIS)) }
    val scrub = rememberUpdatedState(onScrub)
    val width = remember { FloatArray(1) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .areaChartAccessibility(line, description, selected ?: line.lastIndex, accessibilityPointDescription, null, "", scrub)
                .chartScrubbing(
                    line.size,
                    onScrub = { at -> scrub.value(areaChartIndexAt(at.x, width[0], line.size)) },
                    onEnd = { scrub.value(null) },
                ),
        ) {
            width[0] = size.width
            if (line.isEmpty()) return@Canvas
            drawBandChart(line, bands, reveal.value, selected, palette)
        }
        edgeLabels?.let { (start, end) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Text(start, Modifier.weight(1f), color = palette.muted, style = TandemTextStyles.caption)
                Text(end, Modifier.weight(1f), color = palette.muted, style = TandemTextStyles.caption, textAlign = TextAlign.End)
            }
        }
    }
}

/** Names the line and each band of a [BandChart] in its own colours, in the same order as its bands. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BandChartLegend(
    lineLabel: String,
    bandLabels: List<String>,
) {
    val palette = tandemPalette
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        LegendItem(lineLabel) {
            Box(Modifier.width(14.dp).height(3.dp).background(palette.accent, RoundedCornerShape(TandemShapes.pill)))
        }
        bandLabels.forEachIndexed { index, label ->
            LegendItem(label) {
                Box(
                    Modifier
                        .size(
                            12.dp,
                        ).background(palette.accent.copy(alpha = bandAlpha(index)), RoundedCornerShape(TandemShapes.small / 2)),
                )
            }
        }
    }
}

@Composable
private fun LegendItem(
    label: String,
    swatch: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        swatch()
        Text(label, color = tandemPalette.muted, style = TandemTextStyles.caption)
    }
}

private fun bandAlpha(index: Int): Float = 0.16f + 0.12f * index

private fun DrawScope.drawBandChart(
    line: List<Long>,
    bands: List<ChartBand>,
    revealFraction: Float,
    selected: Int?,
    palette: TandemPalette,
) {
    val range = areaChartRange(line + bands.flatMap { it.low + it.high })
    val top = 8.dp.toPx()
    val bottom = size.height - 4.dp.toPx()
    val zeroY = areaChartY(0L, range, top, bottom)
    val hasNegatives = range.first < 0L

    fun point(
        values: List<Long>,
        i: Int,
    ) = Offset(areaChartX(i, line.size, size.width), areaChartY(values[i], range, top, bottom))

    fun path(values: List<Long>) =
        Path().apply { values.indices.forEach { i -> point(values, i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }

    fun inZones(draw: DrawScope.(Color) -> Unit) {
        clipRect(bottom = if (hasNegatives) zeroY else size.height) { draw(palette.accent) }
        if (hasNegatives) clipRect(top = zeroY) { draw(palette.negative) }
    }
    if (hasNegatives) drawLine(palette.border, Offset(0f, zeroY), Offset(size.width, zeroY), 1.dp.toPx())
    val edge = Stroke(1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    clipRect(right = size.width * revealFraction) {
        bands.forEachIndexed { index, band ->
            val area =
                path(band.high).apply {
                    band.low.indices
                        .reversed()
                        .forEach { i -> point(band.low, i).let { lineTo(it.x, it.y) } }
                    close()
                }
            inZones { color -> drawPath(area, color.copy(alpha = bandAlpha(index))) }
            if (band.outlined) {
                inZones { color ->
                    drawPath(path(band.high), color.copy(alpha = 0.6f), style = edge)
                    drawPath(path(band.low), color.copy(alpha = 0.6f), style = edge)
                }
            }
        }
        val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        inZones { color -> drawPath(path(line), color, style = stroke) }
    }
    selected?.takeIf { it in line.indices }?.let { i ->
        val p = point(line, i)
        drawLine(
            palette.muted,
            Offset(p.x, 0f),
            Offset(p.x, size.height),
            1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
        )
        drawCircle(palette.background, 6.dp.toPx(), p)
        drawCircle(if (line[i] < 0L) palette.negative else palette.accent, 4.dp.toPx(), p)
    }
}
