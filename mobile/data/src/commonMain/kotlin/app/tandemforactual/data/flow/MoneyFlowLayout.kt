package app.tandemforactual.data.flow

/**
 * The room a money flow chart has, in pixels. Each column is [width] divided by the number of columns: its node bar on
 * the left and the node labels beside it. [labelHeights] is the height each node's label needs, so no two labels overlap.
 */
data class FlowLayoutSpec(
    val width: Float,
    val height: Float,
    val nodeWidth: Float,
    val nodeGap: Float,
    val minBarHeight: Float,
    val labelHeights: Map<String, Float>,
)

/** Where a node sits: its bar from [top] to [bottom] inside the slot its label also needs. */
data class FlowNodeBox(
    val id: String,
    val column: Int,
    val left: Float,
    val top: Float,
    val bottom: Float,
    val slotTop: Float,
    val slotBottom: Float,
) {
    val center: Float get() = (slotTop + slotBottom) / 2f
}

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
    val pitch: Float,
    val nodeWidth: Float,
    val nodes: List<FlowNodeBox>,
    val bands: List<FlowBand>,
    private val labelHeights: Map<String, Float>,
) {
    /** The node under ([x], [y]), its bar or label, or else the thinnest band within [slop] of it. */
    fun hit(
        x: Float,
        y: Float,
        slop: Float,
    ): FlowHit? {
        nodes
            .firstOrNull { box ->
                val label = (labelHeights[box.id] ?: 0f) / 2f
                val onBar = x >= box.left - slop && x <= box.left + nodeWidth + slop && y >= box.slotTop && y <= box.slotBottom
                val onLabel = x > box.left + nodeWidth && x < box.left + pitch && y >= box.center - label && y <= box.center + label
                onBar || onLabel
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
) {
    var value = 0L
    var slot = 0f
    var bar = 0f
    var top = 0f
    var inOffset = 0f
    var outOffset = 0f
}

private class Segment(
    val link: Int,
    val from: LayoutNode,
    val to: LayoutNode,
    val amount: Long,
)

/**
 * Lays [flow] out in [spec]: one column per layer, nodes stacked in order and centred, bars sized by value and every
 * slot at least as tall as its label. Links that skip a column pass through a hidden slot in each column between.
 */
fun layoutMoneyFlow(
    flow: MoneyFlow,
    spec: FlowLayoutSpec,
): FlowLayout {
    val columnOf =
        flow.nodes
            .map { it.layer }
            .distinct()
            .sorted()
            .withIndex()
            .associate { it.value to it.index }
    val columns = columnOf.size.coerceAtLeast(1)
    val nodes = LinkedHashMap<String, LayoutNode>()
    flow.nodes.forEach { nodes[it.id] = LayoutNode(it.id, columnOf.getValue(it.layer), hop = false) }
    val segments = segments(flow, nodes)
    segments.forEach { segment ->
        segment.from.value = maxOf(segment.from.value, segments.filter { it.from == segment.from }.sumOf { it.amount })
        segment.to.value = maxOf(segment.to.value, segments.filter { it.to == segment.to }.sumOf { it.amount })
    }
    val byColumn = nodes.values.groupBy { it.column }.values
    val minSlot = { node: LayoutNode -> if (node.hop) 0f else maxOf(spec.labelHeights[node.id] ?: 0f, spec.minBarHeight) }
    val needed =
        byColumn.maxOfOrNull { column -> column.sumOf { minSlot(it).toDouble() }.toFloat() + spec.nodeGap * (column.size - 1) } ?: 0f
    val height = maxOf(spec.height, needed / ROOM_FOR_BARS)
    val scale =
        byColumn.minOfOrNull { column -> columnScale(column, height - spec.nodeGap * (column.size - 1), minSlot) }?.takeIf {
            it <
                Float.MAX_VALUE
        }
            ?: 0f
    val pitch = spec.width / columns
    byColumn.forEach { column ->
        column.forEach { node ->
            node.bar = if (node.hop) node.value * scale else maxOf(node.value * scale, spec.minBarHeight)
            node.slot = maxOf(node.bar, minSlot(node))
        }
        var y = (height - column.sumOf { it.slot.toDouble() }.toFloat() - spec.nodeGap * (column.size - 1)) / 2f
        column.forEach { node ->
            node.top = y
            y += node.slot + spec.nodeGap
        }
    }
    val bands = bands(segments, scale, pitch, spec.nodeWidth)
    val boxes =
        nodes.values.filterNot { it.hop }.map { node ->
            val barTop = node.top + (node.slot - node.bar) / 2f
            FlowNodeBox(node.id, node.column, node.column * pitch, barTop, barTop + node.bar, node.top, node.top + node.slot)
        }
    return FlowLayout(spec.width, height, pitch, spec.nodeWidth, boxes, bands, spec.labelHeights)
}

/** Each link as segments between neighbouring columns, adding a hidden hop node in every column a link skips. */
private fun segments(
    flow: MoneyFlow,
    nodes: LinkedHashMap<String, LayoutNode>,
): List<Segment> =
    flow.links.withIndex().flatMap { (index, link) ->
        val from = nodes.getValue(link.from)
        val to = nodes.getValue(link.to)
        val path =
            listOf(from) +
                (from.column + 1 until to.column).map { column ->
                    LayoutNode("hop:$index:$column", column, hop = true).also { nodes[it.id] = it }
                } + to
        path.zipWithNext().map { (a, b) -> Segment(index, a, b, link.amount) }
    }

/** The largest pixels-per-unit at which a column's slots fit [room], found by halving. */
private fun columnScale(
    column: List<LayoutNode>,
    room: Float,
    minSlot: (LayoutNode) -> Float,
): Float {
    val total = column.sumOf { it.value }.toFloat()
    if (total <= 0f) return Float.MAX_VALUE
    var low = 0f
    var high = room / total
    repeat(SOLVE_STEPS) {
        val scale = (low + high) / 2f
        if (column.sumOf { maxOf(it.value * scale, minSlot(it)).toDouble() } <= room) low = scale else high = scale
    }
    return low
}

/** Stacks each node's ribbons in the order of the nodes at their other end, so ribbons cross as little as they can. */
private fun bands(
    segments: List<Segment>,
    scale: Float,
    pitch: Float,
    nodeWidth: Float,
): List<FlowBand> {
    val center = { node: LayoutNode -> node.top + node.slot / 2f }
    segments.forEach { segment ->
        segment.from.outOffset = (segment.from.bar - segments.filter { it.from == segment.from }.sumOf { it.amount } * scale) / 2f
        segment.to.inOffset = (segment.to.bar - segments.filter { it.to == segment.to }.sumOf { it.amount } * scale) / 2f
    }
    val sourceY = HashMap<Segment, Float>()
    val targetY = HashMap<Segment, Float>()
    segments.groupBy { it.from }.forEach { (node, out) ->
        var y = node.top + (node.slot - node.bar) / 2f + node.outOffset
        out.sortedBy { center(it.to) }.forEach {
            sourceY[it] = y
            y += it.amount * scale
        }
    }
    segments.groupBy { it.to }.forEach { (node, into) ->
        var y = node.top + (node.slot - node.bar) / 2f + node.inOffset
        into.sortedBy { center(it.from) }.forEach {
            targetY[it] = y
            y += it.amount * scale
        }
    }
    return segments.map { segment ->
        val x0 = segment.from.column * pitch + if (segment.from.hop) 0f else nodeWidth
        FlowBand(segment.link, x0, sourceY.getValue(segment), segment.to.column * pitch, targetY.getValue(segment), segment.amount * scale)
    }
}

private const val SOLVE_STEPS = 40

/** A ribbon edge is a cubic Bézier with its control points halfway across: three times that half sets its x pull. */
private const val CURVE_PULL = 1.5f

/** The edge height follows smoothstep, 3t² − 2t³. */
private const val SMOOTHSTEP_SQUARE = 3f

/** At least this share of a column's height is left for value-sized bars once every label has its room. */
private const val ROOM_FOR_BARS = 0.7f
