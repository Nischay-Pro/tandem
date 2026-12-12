@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.flow.FlowBand
import app.tandemforactual.data.flow.FlowHit
import app.tandemforactual.data.flow.FlowLayout
import app.tandemforactual.data.flow.FlowLayoutSpec
import app.tandemforactual.data.flow.MoneyFlow
import app.tandemforactual.data.flow.layoutMoneyFlow
import app.tandemforactual.ui.design.theme.TABULAR_NUMERALS
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlin.math.roundToInt

/** A laid-out flow with each node's measured label and colour, kept between frames. */
private class FlowGeometry(
    val layout: FlowLayout,
    val labels: Map<String, TextLayoutResult>,
    val colors: Map<String, Color>,
)

/**
 * A Sankey chart of [flow]: curved ribbons between node bars, every label wrapped in full beside its bar. Columns
 * keep a readable width, so a flow with many columns scrolls sideways on a narrow screen, and the chart grows taller
 * than [minHeight] when its labels need the room. Tapping a node or ribbon selects it; tapping it again clears it.
 */
@Composable
internal fun MoneyFlowChart(
    flow: MoneyFlow,
    words: MoneyFlowWords,
    selection: FlowHit?,
    onSelect: (FlowHit?) -> Unit,
    minHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    val reduceMotion = tandemReduceMotion
    val reveal = remember(flow) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(flow, reduceMotion) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, TandemMotion.CHART_REVEAL_MILLIS)) }
    val lastFocus = remember(flow) { FocusHolder() }
    if (selection != null) lastFocus.value = selection
    val focus = selection ?: lastFocus.value
    val emphasis by animateFloatAsState(if (selection == null) 0f else 1f, tandemMotionSpec(reduceMotion, TandemMotion.COLOR_MILLIS))
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val path = remember { Path() }
    BoxWithConstraints(modifier.fillMaxWidth().semantics { isTraversalGroup = true }) {
        val columns =
            flow.nodes
                .map { it.layer }
                .distinct()
                .size
                .coerceAtLeast(1)
        val width = maxOf(maxWidth, MIN_COLUMN_WIDTH * columns)
        val geometry =
            remember(flow, words, width, minHeight, density, palette) {
                flowGeometry(flow, words, measurer, density, palette, with(density) { Size(width.toPx(), minHeight.toPx()) })
            }
        val related = remember(flow, focus) { flow.related(focus) }
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Box(Modifier.size(width, with(density) { geometry.layout.height.toDp() })) {
                MoneyFlowSemantics(flow, geometry.layout, words, selection, onSelect)
                Canvas(
                    Modifier.size(width, with(density) { geometry.layout.height.toDp() }).pointerInput(geometry, selection) {
                        detectTapGestures { offset ->
                            val hit = geometry.layout.hit(offset.x, offset.y, TAP_SLOP.toPx())
                            onSelect(if (hit == selection) null else hit)
                        }
                    },
                ) {
                    drawMoneyFlow(flow, geometry, related, emphasis, reveal.value, path, palette)
                }
            }
        }
    }
}

private fun flowGeometry(
    flow: MoneyFlow,
    words: MoneyFlowWords,
    measurer: TextMeasurer,
    density: Density,
    palette: TandemPalette,
    size: Size,
): FlowGeometry =
    with(density) {
        val columns =
            flow.nodes
                .map { it.layer }
                .distinct()
                .size
                .coerceAtLeast(1)
        val labelWidth = (size.width / columns - NODE_WIDTH.toPx() - LABEL_PADDING.toPx() * 3).roundToInt().coerceAtLeast(1)
        val style =
            TextStyle(
                fontSize = TandemTypography.caption,
                lineHeight = TandemTypography.tightLineHeight,
                fontFeatureSettings = TABULAR_NUMERALS,
            )
        val labels =
            flow.nodes.associate { node ->
                node.id to measurer.measure(labelText(words, node.id, palette), style, constraints = Constraints(maxWidth = labelWidth))
            }
        val spec =
            FlowLayoutSpec(
                width = size.width,
                height = size.height,
                nodeWidth = NODE_WIDTH.toPx(),
                nodeGap = NODE_GAP.toPx(),
                minBarHeight = MIN_BAR.toPx(),
                labelHeights = labels.mapValues { it.value.size.height + LABEL_PADDING.toPx() * 2 },
            )
        FlowGeometry(layoutMoneyFlow(flow, spec), labels, flow.nodes.associate { it.id to flowColor(flow, it, palette) })
    }

private fun labelText(
    words: MoneyFlowWords,
    id: String,
    palette: TandemPalette,
): AnnotatedString =
    buildAnnotatedString {
        withStyle(SpanStyle(color = palette.text, fontWeight = FontWeight.SemiBold)) { append(words.names.getValue(id)) }
        append("\n")
        withStyle(SpanStyle(color = palette.muted)) { append(words.values.getValue(id)) }
    }

/** The last selection, kept while its highlight fades out after it's cleared. */
private class FocusHolder(
    var value: FlowHit? = null,
)

/** The nodes and links a selection lights up: the selected one and whatever it touches. */
private class FlowRelated(
    val nodes: Set<String>,
    val links: Set<Int>,
)

private fun MoneyFlow.related(focus: FlowHit?): FlowRelated =
    when (focus) {
        is FlowHit.Node -> {
            val touching = links.withIndex().filter { it.value.from == focus.id || it.value.to == focus.id }
            FlowRelated(touching.flatMap { listOf(it.value.from, it.value.to) }.toSet() + focus.id, touching.map { it.index }.toSet())
        }

        is FlowHit.Link -> {
            val link = links.getOrNull(focus.index)
            FlowRelated(setOfNotNull(link?.from, link?.to), setOf(focus.index))
        }

        null -> {
            FlowRelated(emptySet(), emptySet())
        }
    }

private fun DrawScope.drawMoneyFlow(
    flow: MoneyFlow,
    geometry: FlowGeometry,
    related: FlowRelated,
    emphasis: Float,
    reveal: Float,
    path: Path,
    palette: TandemPalette,
) {
    val eased = TandemMotion.movementEasing.transform(reveal)
    val layout = geometry.layout
    clipRect(right = size.width * eased) {
        layout.bands.forEach { band ->
            val color = geometry.colors.getValue(flow.bandColorNode(flow.links[band.link]).id)
            val alpha = mix(BAND_ALPHA, if (band.link in related.links) BAND_FOCUS_ALPHA else BAND_DIM_ALPHA, emphasis)
            path.ribbon(band, MIN_RIBBON.toPx())
            drawPath(path, color.copy(alpha = alpha))
        }
    }
    val corner = CornerRadius(BAR_CORNER.toPx())
    layout.nodes.forEach { box ->
        val dim = mix(1f, if (box.id in related.nodes) 1f else NODE_DIM_ALPHA, emphasis)
        val bar = (box.bottom - box.top) * eased
        val middle = (box.top + box.bottom) / 2f
        drawRoundRect(
            geometry.colors.getValue(box.id).copy(alpha = dim),
            Offset(box.left, middle - bar / 2f),
            Size(layout.nodeWidth, bar),
            corner,
        )
        val label = geometry.labels.getValue(box.id)
        val padding = LABEL_PADDING.toPx()
        val topLeft = Offset(box.left + layout.nodeWidth + padding * 2, box.center - label.size.height / 2f)
        drawRoundRect(
            palette.surface.copy(alpha = LABEL_BACKDROP_ALPHA * eased),
            topLeft - Offset(padding, padding),
            Size(label.size.width + padding * 2, label.size.height + padding * 2),
            corner,
        )
        drawText(label, topLeft = topLeft, alpha = eased * dim)
    }
}

private fun mix(
    from: Float,
    to: Float,
    fraction: Float,
): Float = from + (to - from) * fraction

/** A ribbon along [band]'s top edge and back along its bottom, its curves matching [FlowBand.topAt]. */
private fun Path.ribbon(
    band: FlowBand,
    minThickness: Float,
) {
    val thickness = maxOf(band.thickness, minThickness)
    val middle = (band.x0 + band.x1) / 2f
    reset()
    moveTo(band.x0, band.y0)
    cubicTo(middle, band.y0, middle, band.y1, band.x1, band.y1)
    lineTo(band.x1, band.y1 + thickness)
    cubicTo(middle, band.y1 + thickness, middle, band.y0 + thickness, band.x0, band.y0 + thickness)
    close()
}

/** One invisible, focusable box per node and per link, so screen readers can read and select every part of the chart. */
@Composable
private fun MoneyFlowSemantics(
    flow: MoneyFlow,
    layout: FlowLayout,
    words: MoneyFlowWords,
    selection: FlowHit?,
    onSelect: (FlowHit?) -> Unit,
) {
    val density = LocalDensity.current
    layout.nodes.forEach { box ->
        val hit = FlowHit.Node(box.id)
        Box(
            Modifier
                .offset { IntOffset(box.left.roundToInt(), box.slotTop.roundToInt()) }
                .size(with(density) { layout.pitch.toDp() }, with(density) { (box.slotBottom - box.slotTop).toDp() })
                .flowSemantics(words.nodeDescriptions.getValue(box.id), selection == hit) { onSelect(if (selection == hit) null else hit) },
        )
    }
    flow.links.indices.forEach { index ->
        val band = layout.bands.firstOrNull { it.link == index } ?: return@forEach
        val hit = FlowHit.Link(index)
        val x = (band.x0 + band.x1) / 2f
        val y = band.topAt(x) + band.thickness / 2f
        Box(
            Modifier
                .offset { IntOffset((x - BAND_TARGET.toPx() / 2f).roundToInt(), (y - BAND_TARGET.toPx() / 2f).roundToInt()) }
                .size(BAND_TARGET)
                .flowSemantics(words.bandDescriptions[index], selection == hit) { onSelect(if (selection == hit) null else hit) },
        )
    }
}

private fun Modifier.flowSemantics(
    description: String,
    isSelected: Boolean,
    onToggle: () -> Unit,
): Modifier =
    semantics {
        contentDescription = description
        role = Role.Button
        selected = isSelected
        onClick {
            onToggle()
            true
        }
    }

private val MIN_COLUMN_WIDTH = 112.dp
private val NODE_WIDTH = 10.dp
private val NODE_GAP = 8.dp
private val MIN_BAR = 3.dp
private val MIN_RIBBON = 1.dp
private val BAR_CORNER = 3.dp
private val LABEL_PADDING = 3.dp
private val TAP_SLOP = 6.dp
private val BAND_TARGET = 24.dp
private const val BAND_ALPHA = 0.38f
private const val BAND_FOCUS_ALPHA = 0.72f
private const val BAND_DIM_ALPHA = 0.1f
private const val NODE_DIM_ALPHA = 0.35f
private const val LABEL_BACKDROP_ALPHA = 0.82f
