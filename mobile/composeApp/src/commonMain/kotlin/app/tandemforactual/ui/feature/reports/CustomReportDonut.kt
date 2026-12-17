@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.ui.core.FULL_TURN_DEGREES
import app.tandemforactual.ui.core.HALF_TURN_DEGREES
import app.tandemforactual.ui.core.RING_START_DEGREES
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.charts.areaChartValueLabelStyle
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_total
import app.tandemforactual.ui.generated.resources.reports_chart
import app.tandemforactual.ui.generated.resources.reports_graph_donut_hint
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource

/**
 * Actual's donut rings for [report]: one ring of its rows, or by category and group, the groups that have money inside
 * and every category around them in its group's colour.
 */
@Composable
internal fun donutRings(
    report: CustomReport,
    result: CustomReportResult,
    names: ReportNames,
): List<DonutRing> {
    val palette = tandemPalette
    val groups =
        result.groups
            ?.groups
            .orEmpty()
            .takeIf { report.grouping == ReportGrouping.CATEGORY_GROUP && it.isNotEmpty() }
    if (groups == null) return listOf(DonutRing(reportSeries(report, result, names), SINGLE_INNER, 1f))
    val balance = report.balanceType

    fun series(
        name: String,
        row: ReportRow,
        figure: Long,
        color: Color,
    ) = ReportSeries(name, color, figure, balance.plotted(figure), row.intervals.map(balance::plotted))
    val inner = mutableListOf<ReportSeries>()
    val outer = mutableListOf<ReportSeries>()
    groups.forEachIndexed { index, group ->
        val color = palette.categories[index.mod(palette.categories.size)]
        val sum = group.categories.sumOf { it.totalMinor }
        if (balance.plotted(sum) != 0L) inner += series(names.row(ReportGrouping.GROUP, group.row), group.row, sum, color)
        group.categories.forEachIndexed { i, category ->
            val shade = color.copy(alpha = 1f - (i % SHADES) * SHADE_STEP)
            outer += series(names.row(ReportGrouping.CATEGORY, category), category, category.totalMinor, shade)
        }
    }
    return listOf(DonutRing(inner, TWO_RING_INNER, TWO_RING_MIDDLE), DonutRing(outer, TWO_RING_MIDDLE, 1f))
}

/**
 * Actual's donut graph: each row's share of the whole, or groups inside and their categories around them. Tapping a
 * slice names it in the middle with its figure and share; tapping it again goes back to the total. With [labels] the
 * outer ring shows each share of 5% or more.
 */
@Composable
internal fun ReportDonutGraph(
    state: AppState,
    report: CustomReport,
    result: CustomReportResult,
    names: ReportNames,
    labels: Boolean,
) {
    val palette = tandemPalette
    val rings = donutRings(report, result, names)
    val reveal = remember(rings) { Animatable(0f) }
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(rings) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, TandemMotion.CHART_REVEAL_MILLIS)) }
    var picked by remember(rings) { mutableStateOf<Pair<Int, Int>?>(null) }
    val focus by animateFloatAsState(if (picked == null) 0f else 1f, tandemMotionSpec(reduceMotion, TandemMotion.REVEAL_MILLIS))
    val measurer = rememberTextMeasurer()
    val labelStyle = areaChartValueLabelStyle(palette.background).copy(fontWeight = FontWeight.SemiBold)
    val description = rings.last().slices.joinToString { "${it.name} ${state.maskedCurrency(it.figure)}" }
    SectionCard(stringResource(Res.string.reports_chart), stringResource(Res.string.reports_graph_donut_hint)) {
        SectionCardBody {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Canvas(
                    Modifier
                        .widthIn(max = DONUT_MAX)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .semantics { contentDescription = description }
                        .pointerInput(rings) {
                            detectTapGestures { at -> picked = donutHit(rings, at, size.width.toFloat()).takeUnless { it == picked } }
                        },
                ) {
                    rings.forEachIndexed { r, ring -> drawRing(ring, r, picked, reveal.value, focus) }
                    if (labels) drawShares(rings.last(), measurer, labelStyle)
                }
                DonutCentre(state, rings, picked)
            }
        }
    }
}

@Composable
private fun DonutCentre(
    state: AppState,
    rings: List<DonutRing>,
    picked: Pair<Int, Int>?,
) {
    val palette = tandemPalette
    val ring = rings[picked?.first ?: rings.lastIndex]
    val slice = picked?.let { ring.slices[it.second] }
    val figure = slice?.figure ?: ring.slices.sumOf { it.figure }
    Column(
        Modifier.widthIn(max = CENTRE_MAX).padding(TandemSpacing.small),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(
            slice?.name ?: stringResource(Res.string.home_total),
            color = palette.muted,
            fontSize = TandemTypography.caption,
            textAlign = TextAlign.Center,
        )
        Text(
            state.maskedCurrency(figure),
            color = palette.text,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
            style = tabularTextStyle,
            textAlign = TextAlign.Center,
        )
        slice?.let { Text(share(it.plotted, ring.total), color = palette.muted, fontSize = TandemTypography.caption) }
    }
}

/** The ring and slice under [at] on a square donut [side] wide, or null between rings or outside. */
internal fun donutHit(
    rings: List<DonutRing>,
    at: Offset,
    side: Float,
): Pair<Int, Int>? {
    val radius = side / 2f
    val dx = at.x - radius
    val dy = at.y - radius
    val reach = hypot(dx, dy) / (radius * RING_EXTENT)
    val r = rings.indexOfFirst { reach >= it.inner && reach <= it.outer }.takeIf { it >= 0 } ?: return null
    val degrees = ((atan2(dy, dx) * HALF_TURN_DEGREES / PI).toFloat() - RING_START_DEGREES).mod(FULL_TURN_DEGREES)
    val slice = rings[r].sweeps().indexOfFirst { (start, sweep) -> degrees - (start - RING_START_DEGREES) in 0f..<sweep }
    return slice.takeIf { it >= 0 }?.let { r to it }
}

private fun DrawScope.drawRing(
    ring: DonutRing,
    index: Int,
    picked: Pair<Int, Int>?,
    reveal: Float,
    focus: Float,
) {
    val radius = size.minDimension / 2f * RING_EXTENT
    val middle = radius * (ring.inner + ring.outer) / 2f
    val width = radius * (ring.outer - ring.inner)
    val eased = TandemMotion.movementEasing.transform(reveal)
    ring.sweeps().forEachIndexed { i, (start, sweep) ->
        if (sweep <= 0f) return@forEachIndexed
        val chosen = picked == index to i
        val grow = if (chosen) PICKED_GROWTH * focus * width else 0f
        val alpha = if (picked == null || chosen) 1f else 1f - FADE * focus
        drawArc(
            ring.slices[i].color.copy(alpha = ring.slices[i].color.alpha * alpha),
            RING_START_DEGREES + (start - RING_START_DEGREES) * eased,
            (sweep - GAP_DEGREES.coerceAtMost(sweep / 2f)) * eased,
            useCenter = false,
            topLeft = Offset(center.x - middle, center.y - middle),
            size = Size(middle * 2f, middle * 2f),
            style = Stroke(width + grow),
        )
    }
}

private fun DrawScope.drawShares(
    ring: DonutRing,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val radius = size.minDimension / 2f * RING_EXTENT * (ring.inner + ring.outer) / 2f
    ring.sweeps().forEachIndexed { i, (start, sweep) ->
        if (sweep / FULL_TURN_DEGREES < LABEL_THRESHOLD) return@forEachIndexed
        val angle = (start + sweep / 2f) * PI / HALF_TURN_DEGREES
        val layout = measurer.measure(share(ring.slices[i].plotted, ring.total), style)
        val x = center.x + radius * cos(angle).toFloat() - layout.size.width / 2f
        val y = center.y + radius * sin(angle).toFloat() - layout.size.height / 2f
        drawText(layout, topLeft = Offset(x, y))
    }
}

private fun share(
    part: Long,
    total: Long,
): String = if (total <= 0L) "0%" else "${(part.coerceAtLeast(0L) * PERCENT / total.toDouble()).roundToInt()}%"

private const val GAP_DEGREES = 1.2f
private const val RING_EXTENT = 0.92f
private const val SINGLE_INNER = 0.58f
private const val TWO_RING_INNER = 0.38f
private const val TWO_RING_MIDDLE = 0.66f
private const val PICKED_GROWTH = 0.18f
private const val FADE = 0.55f
private const val SHADES = 4
private const val SHADE_STEP = 0.18f
private const val LABEL_THRESHOLD = 0.05f
private const val PERCENT = 100.0
private val DONUT_MAX = 300.dp
private val CENTRE_MAX = 150.dp
