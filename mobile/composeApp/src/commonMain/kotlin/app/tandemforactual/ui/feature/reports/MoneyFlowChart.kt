@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.flow.FlowBand
import app.tandemforactual.data.flow.FlowHit
import app.tandemforactual.data.flow.FlowLayout
import app.tandemforactual.data.flow.MoneyFlow
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlin.math.roundToInt

/**
 * A Sankey chart of [flow]: curved ribbons between node bars, every label wrapped in full beside or above its bar and
 * never over a ribbon's end. The chart fits the width it has, scrolling sideways only when a word wouldn't fit, and
 * grows taller than [minHeight] when its labels need the room. Tapping a node or ribbon selects it; again clears it.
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
        val available = with(density) { maxWidth.toPx() }
        val geometry =
            remember(flow, words, available, minHeight, density, palette) {
                flowGeometry(flow, words, measurer, density, palette, Size(available, with(density) { minHeight.toPx() }))
            }
        val related = remember(flow, focus) { flow.related(focus) }
        val size = with(density) { DpSize(geometry.layout.width.toDp(), geometry.layout.height.toDp()) }
        Box(Modifier.fillMaxWidth().clipToBounds().horizontalScroll(rememberScrollState())) {
            Box(Modifier.size(size)) {
                Canvas(
                    Modifier.size(size).pointerInput(geometry, selection) {
                        detectTapGestures { offset ->
                            val hit = geometry.layout.hit(offset.x, offset.y, TAP_SLOP.toPx())
                            onSelect(if (hit == selection) null else hit)
                        }
                    },
                ) {
                    drawMoneyFlow(geometry, related, FlowFrame(emphasis, reveal.value), path)
                }
                MoneyFlowSemantics(flow, geometry.layout, words, selection, onSelect)
            }
        }
    }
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

/** How far a selection's highlight and the chart's entrance have got. */
private class FlowFrame(
    val emphasis: Float,
    val reveal: Float,
)

private fun DrawScope.drawMoneyFlow(
    geometry: FlowGeometry,
    related: FlowRelated,
    frame: FlowFrame,
    path: Path,
) {
    val eased = TandemMotion.movementEasing.transform(frame.reveal)
    val layout = geometry.layout
    clipRect(right = size.width * eased) {
        layout.bands.forEach { band ->
            val alpha = mix(BAND_ALPHA, if (band.link in related.links) BAND_FOCUS_ALPHA else BAND_DIM_ALPHA, frame.emphasis)
            path.ribbon(band, MIN_RIBBON.toPx())
            drawPath(path, geometry.brushes.getValue(band.link), alpha = alpha)
        }
    }
    val corner = CornerRadius(BAR_CORNER.toPx())
    val halo = Stroke(width = HALO.toPx(), join = StrokeJoin.Round)
    layout.nodes.forEach { box ->
        val dim = mix(1f, if (box.id in related.nodes) 1f else NODE_DIM_ALPHA, frame.emphasis)
        val bar = (box.bottom - box.top) * eased
        val middle = (box.top + box.bottom) / 2f
        drawRoundRect(
            geometry.colors.getValue(box.id).copy(alpha = dim),
            Offset(box.left, middle - bar / 2f),
            Size(layout.nodeWidth, bar),
            corner,
        )
        val topLeft = Offset(box.label.left, box.label.top)
        drawText(geometry.halos.getValue(box.id), topLeft = topLeft, alpha = eased, drawStyle = halo)
        drawText(geometry.labels.getValue(box.id), topLeft = topLeft, alpha = eased * dim)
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
        val target = layout.target(box, 0f)
        Box(
            Modifier
                .offset { IntOffset(target.left.roundToInt(), target.top.roundToInt()) }
                .size(with(density) { DpSize((target.right - target.left).toDp(), (target.bottom - target.top).toDp()) })
                .flowSemantics(words.nodeDescriptions.getValue(box.id), selection == hit) { onSelect(if (selection == hit) null else hit) },
        )
    }
    val targetSize = with(density) { BAND_TARGET.toPx() }
    flow.links.indices.forEach { index ->
        val target = layout.bandTarget(index, targetSize) ?: return@forEach
        val hit = FlowHit.Link(index)
        Box(
            Modifier
                .offset { IntOffset(target.left.roundToInt(), target.top.roundToInt()) }
                .size(with(density) { DpSize((target.right - target.left).toDp(), (target.bottom - target.top).toDp()) })
                .flowSemantics(words.bandDescriptions[index], selection == hit) { onSelect(if (selection == hit) null else hit) },
        )
    }
}

@Composable
private fun Modifier.flowSemantics(
    description: String,
    isSelected: Boolean,
    onToggle: () -> Unit,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val outline = tandemPalette.outline
    return semantics {
        contentDescription = description
        role = Role.Button
        selected = isSelected
        onClick {
            onToggle()
            true
        }
    }.onFocusChanged { focused = it.isFocused }
        .onKeyEvent { event ->
            if (event.type == KeyEventType.KeyUp && event.key in listOf(Key.Enter, Key.NumPadEnter, Key.Spacebar)) {
                onToggle()
                true
            } else {
                false
            }
        }.border(2.dp, if (focused) outline else Color.Transparent)
        .focusable()
}

private val MIN_RIBBON = 1.dp
private val BAR_CORNER = 2.dp
private val HALO = 3.dp
private val TAP_SLOP = 6.dp
private val BAND_TARGET = 24.dp
private const val BAND_ALPHA = 0.3f
private const val BAND_FOCUS_ALPHA = 0.6f
private const val BAND_DIM_ALPHA = 0.08f
private const val NODE_DIM_ALPHA = 0.35f
