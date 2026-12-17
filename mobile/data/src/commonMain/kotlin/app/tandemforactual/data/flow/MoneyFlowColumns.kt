package app.tandemforactual.data.flow

/** How wide a label gutter beside an outer column wants to be: [natural] keeps every label line whole, [least] its longest word. */
data class FlowGutter(
    val natural: Float,
    val least: Float,
)

/** Where a chart's columns go: bars from [leading], [pitch] apart, [trailing] left after the last, [width] in all. */
data class FlowColumns(
    val width: Float,
    val leading: Float,
    val trailing: Float,
    val pitch: Float,
)

/**
 * Fits [columns] bars at least [minPitch] apart and the outer columns' label gutters into [available] pixels. Gutters
 * take their natural width, up to a share of the chart, and narrow towards their longest word when room runs out; only
 * when even that doesn't fit is the chart wider than [available], so it scrolls instead of cutting a word.
 */
fun flowColumns(
    available: Float,
    columns: Int,
    nodeWidth: Float,
    minPitch: Float,
    leading: FlowGutter,
    trailing: FlowGutter,
): FlowColumns {
    val bars = nodeWidth + (columns - 1).coerceAtLeast(0) * minPitch
    val lead = leading.capped(available * MAX_GUTTER_SHARE)
    val trail = trailing.capped(available * MAX_GUTTER_SHARE)
    val spare = (lead.natural - lead.least) + (trail.natural - trail.least)
    val room = available - bars - lead.least - trail.least
    val fit = if (spare > 0f) (room / spare).coerceIn(0f, 1f) else 1f
    val start = lead.least + (lead.natural - lead.least) * fit
    val end = trail.least + (trail.natural - trail.least) * fit
    val width = maxOf(available, start + end + bars)
    val pitch = if (columns > 1) (width - start - end - nodeWidth) / (columns - 1) else 0f
    return FlowColumns(width, start, end, pitch)
}

private fun FlowGutter.capped(cap: Float): FlowGutter = FlowGutter(maxOf(least, minOf(natural, cap)), least)

/** An outer column's labels never take more than this share of the chart's width unless a word needs it. */
private const val MAX_GUTTER_SHARE = 0.3f

/**
 * Each node's column, left to right: one for each layer, except that a node money reaches from another node of its own
 * layer, such as an account a transfer comes into, sits a column after that node, as Actual's chart places it. Nodes
 * that send money round in a circle within a layer stay where the circle is entered.
 */
internal fun flowColumnIndex(
    nodes: List<FlowNode>,
    links: List<FlowLink>,
): Map<String, Int> {
    val layerOf = nodes.associate { it.id to it.layer }
    val inner = links.filter { it.from != it.to && it.from in layerOf && layerOf[it.from] == layerOf[it.to] }
    val depth = nodes.associate { it.id to 0 }.toMutableMap()
    val waiting = inner.groupingBy { it.to }.eachCount().toMutableMap()
    val ready = ArrayDeque(nodes.map { it.id }.filter { it !in waiting })
    while (ready.isNotEmpty()) {
        val id = ready.removeFirst()
        inner.filter { it.from == id }.forEach { link ->
            depth[link.to] = maxOf(depth.getValue(link.to), depth.getValue(id) + 1)
            waiting[link.to] = waiting.getValue(link.to) - 1
            if (waiting.getValue(link.to) == 0) ready.add(link.to)
        }
    }
    val columns = HashMap<String, Int>()
    var start = 0
    nodes.map { it.layer }.distinct().sorted().forEach { layer ->
        val members = nodes.filter { it.layer == layer }
        members.forEach { columns[it.id] = start + depth.getValue(it.id) }
        start += members.maxOf { depth.getValue(it.id) } + 1
    }
    return columns
}
