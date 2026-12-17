package app.tandemforactual.data.flow

/** Where a node's label sits: before its bar in the first column, after it in the last, above it in between. */
enum class FlowLabelSide {
    START,
    END,
    ABOVE,
}

/** A rectangle in the chart, in pixels. */
data class FlowRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun contains(
        x: Float,
        y: Float,
    ): Boolean = x in left..right && y in top..bottom
}

/** A measured label, in pixels. */
data class FlowSize(
    val width: Float,
    val height: Float,
)

/**
 * The room a money flow chart has, in pixels: bars start at [leading] and sit [pitch] apart, and each node's measured
 * label in [labels] is placed [labelGap] from its bar, beside it in the outer columns and above it in the others.
 */
data class FlowLayoutSpec(
    val width: Float,
    val height: Float,
    val leading: Float,
    val pitch: Float,
    val nodeWidth: Float,
    val nodeGap: Float,
    val minBarHeight: Float,
    val labelGap: Float,
    val labels: Map<String, FlowSize>,
)

/** Where a node sits: its bar from [top] to [bottom] and its [label], both inside the slot from [slotTop] to [slotBottom]. */
data class FlowNodeBox(
    val id: String,
    val column: Int,
    val left: Float,
    val top: Float,
    val bottom: Float,
    val slotTop: Float,
    val slotBottom: Float,
    val side: FlowLabelSide,
    val label: FlowRect,
)

/**
 * One ribbon of a link, from ([x0], [y0]) to ([x1], [y1]) along its top edge and [thickness] deep. A link that skips a
 * column is drawn as one ribbon per column it crosses, all with the same [link].
 */
data class FlowBand(
    val link: Int,
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val thickness: Float,
) {
    /** The top edge's height at [x]: a smooth S-curve, flat where it leaves and where it arrives. */
    fun topAt(x: Float): Float {
        val span = x1 - x0
        if (span <= 0f) return y0
        val target = ((x - x0) / span).coerceIn(0f, 1f)
        var low = 0f
        var high = 1f
        repeat(SOLVE_STEPS) {
            val t = (low + high) / 2f
            if (CURVE_PULL * t - CURVE_PULL * t * t + t * t * t < target) low = t else high = t
        }
        val t = (low + high) / 2f
        return y0 + (y1 - y0) * (SMOOTHSTEP_SQUARE * t * t - 2f * t * t * t)
    }
}

/** What a tap landed on. */
sealed interface FlowHit {
    data class Node(
        val id: String,
    ) : FlowHit

    data class Link(
        val index: Int,
    ) : FlowHit
}

/** A laid-out money flow: [height] may be taller than asked so every label fits. */
class FlowLayout(
    val width: Float,
    val height: Float,
    val nodeWidth: Float,
    val nodes: List<FlowNodeBox>,
    val bands: List<FlowBand>,
) {
    /** The area that selects [box]: its bar's column of the slot, widened by [slop], and its label. */
    fun target(
        box: FlowNodeBox,
        slop: Float,
    ): FlowRect =
        FlowRect(
            minOf(box.left - slop, box.label.left),
            minOf(box.slotTop, box.label.top),
            maxOf(box.left + nodeWidth + slop, box.label.right),
            maxOf(box.slotBottom, box.label.bottom),
        )

    /** A square of [size] on the middle of [link]'s first ribbon, trimmed sideways where it would cover a label. */
    fun bandTarget(
        link: Int,
        size: Float,
    ): FlowRect? {
        val band = bands.firstOrNull { it.link == link } ?: return null
        val x = (band.x0 + band.x1) / 2f
        val y = band.topAt(x) + band.thickness / 2f
        var rect = FlowRect(x - size / 2f, y - size / 2f, x + size / 2f, y + size / 2f)
        nodes.map { it.label }.filter { it.top < rect.bottom && rect.top < it.bottom }.forEach { label ->
            rect =
                if ((label.left + label.right) / 2f < x) {
                    rect.copy(left = maxOf(rect.left, label.right))
                } else {
                    rect.copy(right = minOf(rect.right, label.left))
                }
        }
        return rect
    }

    /** The node under ([x], [y]), its bar or label, or else the thinnest band within [slop] of it. */
    fun hit(
        x: Float,
        y: Float,
        slop: Float,
    ): FlowHit? {
        nodes
            .firstOrNull { box ->
                val bar = FlowRect(box.left - slop, box.slotTop, box.left + nodeWidth + slop, box.slotBottom)
                bar.contains(x, y) || box.label.contains(x, y)
            }?.let { return FlowHit.Node(it.id) }
        return bands
            .filter { band ->
                val top = band.topAt(x)
                x >= band.x0 && x <= band.x1 && y >= top - slop && y <= top + band.thickness + slop
            }.minByOrNull { it.thickness }
            ?.let { FlowHit.Link(it.link) }
    }
}

private class LayoutNode(
    val id: String,
    val column: Int,
    val hop: Boolean,
    val side: FlowLabelSide,
    val label: FlowSize,
) {
    var value = 0L
    var bar = 0f
    var slot = 0f
    var top = 0f
    var barTop = 0f
    var inOffset = 0f
    var outOffset = 0f

    fun barAt(
        scale: Float,
        spec: FlowLayoutSpec,
    ): Float = if (hop) value * scale else maxOf(value * scale, spec.minBarHeight)

    /** The height this node needs at [scale]: its bar, and room for its label beside or above it. */
    fun slotAt(
        scale: Float,
        spec: FlowLayoutSpec,
    ): Float {
        val bar = barAt(scale, spec)
        return when {
            hop -> bar
            side == FlowLabelSide.ABOVE -> label.height + spec.labelGap + bar
            else -> maxOf(bar, label.height)
        }
    }

    fun box(spec: FlowLayoutSpec): FlowNodeBox {
        val left = spec.leading + column * spec.pitch
        val middle = barTop + bar / 2f
        val half = label.height / 2f
        val rect =
            when (side) {
                FlowLabelSide.START -> {
                    FlowRect(left - spec.labelGap - label.width, middle - half, left - spec.labelGap, middle + half)
                }

                FlowLabelSide.END -> {
                    val start = left + spec.nodeWidth + spec.labelGap
                    FlowRect(start, middle - half, start + label.width, middle + half)
                }

                FlowLabelSide.ABOVE -> {
                    val center = left + spec.nodeWidth / 2f
                    FlowRect(center - label.width / 2f, top, center + label.width / 2f, top + label.height)
                }
            }
        return FlowNodeBox(id, column, left, barTop, barTop + bar, top, top + slot, side, rect)
    }
}

private class Segment(
    val link: Int,
    val from: LayoutNode,
    val to: LayoutNode,
    val amount: Long,
)

/** The first column's labels sit before their bars and the last column's after, outside the ribbons; the rest above. */
private fun labelSide(
    column: Int,
    columns: Int,
): FlowLabelSide =
    when (column) {
        columns - 1 -> FlowLabelSide.END
        0 -> FlowLabelSide.START
        else -> FlowLabelSide.ABOVE
    }

/**
 * Lays [flow] out in [spec]: nodes in their columns, stacked in order and centred, bars sized by value and every
 * slot tall enough for its label. Links that skip a column pass through a hidden slot in each column between.
 */
fun layoutMoneyFlow(
    flow: MoneyFlow,
    spec: FlowLayoutSpec,
): FlowLayout {
    val nodes = LinkedHashMap<String, LayoutNode>()
    flow.nodes.forEach {
        val column = flow.columns.getValue(it.id)
        nodes[it.id] = LayoutNode(it.id, column, false, labelSide(column, flow.columnCount), spec.labels[it.id] ?: NO_LABEL)
    }
    val segments = segments(flow, nodes)
    segments.forEach { segment ->
        segment.from.value = maxOf(segment.from.value, segments.filter { it.from == segment.from }.sumOf { it.amount })
        segment.to.value = maxOf(segment.to.value, segments.filter { it.to == segment.to }.sumOf { it.amount })
    }
    val byColumn = nodes.values.groupBy { it.column }.values
    val needed = byColumn.maxOfOrNull { column -> stacked(column, 0f, spec) } ?: 0f
    val height = maxOf(spec.height, needed / ROOM_FOR_BARS)
    val scale = byColumn.minOfOrNull { columnScale(it, height, spec) }?.takeIf { it < Float.MAX_VALUE } ?: 0f
    byColumn.forEach { column ->
        column.forEach { node ->
            node.bar = node.barAt(scale, spec)
            node.slot = node.slotAt(scale, spec)
        }
        var y = (height - stacked(column, scale, spec)) / 2f
        column.forEach { node ->
            node.top = y
            node.barTop = if (node.side == FlowLabelSide.ABOVE) y + node.slot - node.bar else y + (node.slot - node.bar) / 2f
            y += node.slot + spec.nodeGap
        }
    }
    val bands = bands(segments, scale, spec)
    return FlowLayout(spec.width, height, spec.nodeWidth, nodes.values.filterNot { it.hop }.map { it.box(spec) }, bands)
}

/** A column's height at [scale]: its slots and the gaps between them. */
private fun stacked(
    column: List<LayoutNode>,
    scale: Float,
    spec: FlowLayoutSpec,
): Float = column.sumOf { it.slotAt(scale, spec).toDouble() }.toFloat() + spec.nodeGap * (column.size - 1)

/**
 * Each link as segments between neighbouring columns, adding a hidden hop node in every column a link skips. A link that
 * doesn't run left to right, which only money going round in a circle has, isn't drawn.
 */
private fun segments(
    flow: MoneyFlow,
    nodes: LinkedHashMap<String, LayoutNode>,
): List<Segment> =
    flow.links.withIndex().flatMap { (index, link) ->
        val from = nodes.getValue(link.from)
        val to = nodes.getValue(link.to)
        if (to.column <= from.column) return@flatMap emptyList()
        val path =
            listOf(from) +
                (from.column + 1 until to.column).map { column ->
                    LayoutNode("hop:$index:$column", column, true, FlowLabelSide.END, NO_LABEL).also { nodes[it.id] = it }
                } + to
        path.zipWithNext().map { (a, b) -> Segment(index, a, b, link.amount) }
    }

/** The largest pixels-per-unit at which a column fits [height], found by halving. */
private fun columnScale(
    column: List<LayoutNode>,
    height: Float,
    spec: FlowLayoutSpec,
): Float {
    val total = column.sumOf { it.value }.toFloat()
    if (total <= 0f) return Float.MAX_VALUE
    var low = 0f
    var high = height / total
    repeat(SOLVE_STEPS) {
        val scale = (low + high) / 2f
        if (stacked(column, scale, spec) <= height) low = scale else high = scale
    }
    return low
}

/** Stacks each node's ribbons in the order of the nodes at their other end, so ribbons cross as little as they can. */
private fun bands(
    segments: List<Segment>,
    scale: Float,
    spec: FlowLayoutSpec,
): List<FlowBand> {
    val center = { node: LayoutNode -> node.barTop + node.bar / 2f }
    segments.forEach { segment ->
        segment.from.outOffset = (segment.from.bar - segments.filter { it.from == segment.from }.sumOf { it.amount } * scale) / 2f
        segment.to.inOffset = (segment.to.bar - segments.filter { it.to == segment.to }.sumOf { it.amount } * scale) / 2f
    }
    val sourceY = HashMap<Segment, Float>()
    val targetY = HashMap<Segment, Float>()
    segments.groupBy { it.from }.forEach { (node, out) ->
        var y = node.barTop + node.outOffset
        out.sortedBy { center(it.to) }.forEach {
            sourceY[it] = y
            y += it.amount * scale
        }
    }
    segments.groupBy { it.to }.forEach { (node, into) ->
        var y = node.barTop + node.inOffset
        into.sortedBy { center(it.from) }.forEach {
            targetY[it] = y
            y += it.amount * scale
        }
    }
    return segments.map { segment ->
        val x0 = spec.leading + segment.from.column * spec.pitch + if (segment.from.hop) 0f else spec.nodeWidth
        val x1 = spec.leading + segment.to.column * spec.pitch
        FlowBand(segment.link, x0, sourceY.getValue(segment), x1, targetY.getValue(segment), segment.amount * scale)
    }
}

private val NO_LABEL = FlowSize(0f, 0f)

private const val SOLVE_STEPS = 40

/** A ribbon edge is a cubic Bézier with its control points halfway across: three times that half sets its x pull. */
private const val CURVE_PULL = 1.5f

/** The edge height follows smoothstep, 3t² − 2t³. */
private const val SMOOTHSTEP_SQUARE = 3f

/** At least this share of a column's height is left for value-sized bars once every label has its room. */
private const val ROOM_FOR_BARS = 0.7f
