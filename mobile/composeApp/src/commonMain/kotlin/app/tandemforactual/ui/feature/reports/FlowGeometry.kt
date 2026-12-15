package app.tandemforactual.ui.feature.reports

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.flow.FlowGutter
import app.tandemforactual.data.flow.FlowLayout
import app.tandemforactual.data.flow.FlowLayoutSpec
import app.tandemforactual.data.flow.FlowNode
import app.tandemforactual.data.flow.FlowSize
import app.tandemforactual.data.flow.MoneyFlow
import app.tandemforactual.data.flow.flowColumns
import app.tandemforactual.data.flow.layoutMoneyFlow
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemTypography
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A laid-out flow with each node's measured label, the halo drawn behind it, and its colour, kept between frames. */
internal class FlowGeometry(
    val layout: FlowLayout,
    val labels: Map<String, TextLayoutResult>,
    val halos: Map<String, TextLayoutResult>,
    val colors: Map<String, Color>,
    val brushes: Map<Int, Brush>,
)

/**
 * Lays [flow] out in [room], taller when its labels need it: the first column's labels in a gutter before their bars,
 * the last column's after theirs and the rest above their bars, each wrapped to fit and never broken inside a word.
 */
internal fun flowGeometry(
    flow: MoneyFlow,
    words: MoneyFlowWords,
    measurer: TextMeasurer,
    density: Density,
    palette: TandemPalette,
    room: Size,
): FlowGeometry =
    with(density) {
        val layers =
            flow.nodes
                .map { it.layer }
                .distinct()
                .sorted()
        val last = layers.lastIndex
        val columnOf = flow.nodes.associate { it.id to layers.indexOf(it.layer) }
        val gap = LABEL_GAP.toPx()
        val text = FlowLabelText(words, measurer)
        val inColumn = { column: Int -> flow.nodes.filter { columnOf[it.id] == column } }
        val leading = if (last > 0) text.gutter(inColumn(0), gap) else FlowGutter(0f, 0f)
        val inner = flow.nodes.filter { columnOf.getValue(it.id) in 1 until last }
        val minPitch = maxOf(MIN_PITCH.toPx(), (inner.maxOfOrNull(text::longestWord) ?: 0f) + gap * 2)
        val columns = flowColumns(room.width, layers.size, NODE_WIDTH.toPx(), minPitch, leading, text.gutter(inColumn(last), gap))
        val labelWidth = { node: FlowNode ->
            when (columnOf.getValue(node.id)) {
                last -> columns.trailing - gap
                0 -> columns.leading - gap
                else -> columns.pitch - gap * 2
            }
        }
        val align = { node: FlowNode ->
            when (columnOf.getValue(node.id)) {
                last -> TextAlign.Start
                0 -> TextAlign.End
                else -> TextAlign.Center
            }
        }
        val labels = flow.nodes.associate { it.id to text.measure(it.id, labelWidth(it), align(it), palette.text, palette.muted) }
        val halos = flow.nodes.associate { it.id to text.measure(it.id, labelWidth(it), align(it), palette.surface, palette.surface) }
        val spec =
            FlowLayoutSpec(
                width = columns.width,
                height = room.height,
                leading = columns.leading,
                pitch = columns.pitch,
                nodeWidth = NODE_WIDTH.toPx(),
                nodeGap = NODE_GAP.toPx(),
                minBarHeight = MIN_BAR.toPx(),
                labelGap = gap,
                labels = labels.mapValues { (_, label) -> FlowSize(label.size.width.toFloat(), label.size.height.toFloat()) },
            )
        val layout = layoutMoneyFlow(flow, spec)
        val colors = flow.nodes.associate { it.id to flowColor(flow, it, palette) }
        FlowGeometry(layout, labels, halos, colors, bandBrushes(flow, layout, colors))
    }

/** Each link's ribbon colour, blending from its source's colour to its target's across every column it crosses. */
private fun bandBrushes(
    flow: MoneyFlow,
    layout: FlowLayout,
    colors: Map<String, Color>,
): Map<Int, Brush> =
    layout.bands.groupBy { it.link }.mapValues { (index, bands) ->
        val link = flow.links[index]
        Brush.horizontalGradient(
            listOf(colors.getValue(link.from), colors.getValue(link.to)),
            startX = bands.minOf { it.x0 },
            endX = bands.maxOf { it.x1 },
        )
    }

/** Measures node labels: the name over its amount, in the chart's caption style. */
private class FlowLabelText(
    private val words: MoneyFlowWords,
    private val measurer: TextMeasurer,
) {
    private val style =
        TextStyle(
            fontSize = TandemTypography.caption,
            lineHeight = TandemTypography.tightLineHeight,
            fontFeatureSettings = TABULAR_NUMERALS,
        )

    private fun text(
        id: String,
        name: Color,
        value: Color,
    ): AnnotatedString =
        buildAnnotatedString {
            withStyle(SpanStyle(color = name, fontWeight = FontWeight.SemiBold)) { append(words.names.getValue(id)) }
            append("\n")
            withStyle(SpanStyle(color = value)) { append(words.values.getValue(id)) }
        }

    fun measure(
        id: String,
        width: Float,
        align: TextAlign,
        name: Color,
        value: Color,
    ): TextLayoutResult =
        measurer.measure(
            text(id, name, value),
            style.copy(textAlign = align),
            constraints = Constraints(maxWidth = ceil(width).roundToInt().coerceAtLeast(1)),
        )

    /** The widest word in a node's label, which its column must have room for. */
    fun longestWord(node: FlowNode): Float =
        (words.names.getValue(node.id).split(' ') + words.values.getValue(node.id)).maxOf { word ->
            measurer
                .measure(word, style.copy(fontWeight = FontWeight.SemiBold))
                .size.width
                .toFloat()
        }

    /** The room an outer column's labels want beside their bars: each line whole, or at least each word. */
    fun gutter(
        nodes: List<FlowNode>,
        gap: Float,
    ): FlowGutter {
        val natural =
            nodes.maxOfOrNull {
                measurer
                    .measure(text(it.id, Color.Unspecified, Color.Unspecified), style)
                    .size.width
                    .toFloat()
            }
        return FlowGutter((natural ?: 0f) + gap, (nodes.maxOfOrNull(::longestWord) ?: 0f) + gap)
    }
}

private val NODE_WIDTH = 8.dp
private val NODE_GAP = 10.dp
private val MIN_BAR = 3.dp
private val LABEL_GAP = 6.dp
private val MIN_PITCH = 56.dp
