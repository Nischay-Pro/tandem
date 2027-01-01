package app.tandemforactual.data.flow

/**
 * Actual 27.1's grouping: in each column but the accounts, the nodes worth less than the card's share go into one Other
 * when there are two or more, and then a column with more than [maxNodes] nodes gives up its smallest, one at a time.
 */
internal fun FlowGraph.groupByShare(
    meta: SankeyCardMeta,
    maxNodes: Int,
) {
    if (meta.groupBelow < NO_GROUPING) groupSmallShares(meta.groupBelow)
    var crowded = nextCrowded(toFlow(), meta, maxNodes, emptyList())
    while (crowded != null) {
        moveToOther(crowded.node, crowded.other, inPlace = false)
        crowded = nextCrowded(toFlow(), meta, maxNodes, crowded.keptOrder)
    }
}

/** What flows into and out of each node, summed once for a whole flow. */
internal class FlowValues(
    flow: MoneyFlow,
) {
    private val columns = SankeyColumns(flow)
    private val into = HashMap<String, Long>()
    private val out = HashMap<String, Long>()
    private val intoAccounts = HashMap<String, Long>()

    init {
        flow.links.forEach { link ->
            into[link.to] = (into[link.to] ?: 0L) + link.amount
            out[link.from] = (out[link.from] ?: 0L) + link.amount
            if (link.amount > 0L && flow.node(link.to)?.layer == FlowLayer.ACCOUNT) {
                intoAccounts[link.from] = (intoAccounts[link.from] ?: 0L) + link.amount
            }
        }
    }

    /**
     * What a node is worth to its column's percentages: an income category what it pays into accounts, an account the
     * larger of its two flows, and any other node what flows into it, or out of it in the first column or when nothing
     * flows in.
     */
    fun share(node: FlowNode): Long =
        if (node.layer == FlowLayer.ACCOUNT) {
            maxOf(into[node.id] ?: 0L, out[node.id] ?: 0L)
        } else {
            size(node, column(node))
        }

    fun column(node: FlowNode): Int = columns.of(node)

    /** What a node is worth when Actual picks the smallest in [column], which for an account is what flows into it. */
    fun size(
        node: FlowNode,
        column: Int,
    ): Long {
        if (node.layer == FlowLayer.INCOME_CATEGORY) return intoAccounts[node.id] ?: 0L
        val received = if (column == 0) 0L else into[node.id] ?: 0L
        return if (received > 0L) received else out[node.id] ?: 0L
    }
}

private fun FlowGraph.groupSmallShares(percent: Double) {
    val flow = toFlow()
    val worth = FlowValues(flow)
    val values = flow.nodes.associate { it.id to worth.share(it) }
    val columnOf = { node: FlowNode -> if (node.layer == FlowLayer.ACCOUNT) ACCOUNT_SHARES else worth.column(node) }
    val sums = flow.nodes.groupBy(columnOf).mapValues { (_, nodes) -> nodes.sumOf { values.getValue(it.id) } }
    val small =
        flow.nodes.filter { node ->
            val value = values.getValue(node.id)
            val sum = sums.getValue(columnOf(node))
            // Like Actual, which divides by a negative sum too and reads a sum of zero as a share of nothing.
            val share = if (sum != 0L) value.toDouble() / sum * PERCENT else 0.0
            node.layer != FlowLayer.ACCOUNT && node.groupable && value > 0L && share < percent
        }
    val grouped = small.groupBy { it.layer }.filterValues { it.size > 1 }
    grouped.entries.sortedBy { it.key }.forEach { (layer, nodes) ->
        nodes.forEach { moveToOther(it, otherId(layer.key), inPlace = false) }
    }
}

/** A node the height limit folds away, the Other it goes into, and the column order to keep for the next one. */
private class Crowded(
    val node: FlowNode,
    val other: String,
    val keptOrder: List<Int>,
)

/**
 * The next node the height limit folds away, or null when every column fits. Columns are tried in [order], or in the
 * order their first nodes were added when it is empty.
 */
private fun nextCrowded(
    flow: MoneyFlow,
    meta: SankeyCardMeta,
    maxNodes: Int,
    order: List<Int>,
): Crowded? {
    val columns = SankeyColumns(flow, meta.layerFrom..meta.layerTo)
    val values = FlowValues(flow)
    val shown = flow.nodes.filter { it.layer >= meta.layerFrom && it.layer <= meta.layerTo }
    val byColumn = shown.groupBy(columns::of)
    val tried = order.ifEmpty { byColumn.keys.toList() }
    return tried.firstNotNullOfOrNull { column ->
        val nodes = byColumn[column].orEmpty()
        // Like Actual, an income category that had money taken back is never folded into an Other.
        val ordinary = nodes.filter { it.groupable && (it.layer != FlowLayer.INCOME_CATEGORY || values.size(it, column) > 0L) }
        if (ordinary.isEmpty() || columns.heights.getValue(column) <= maxNodes) {
            null
        } else {
            val smallest = ordinary.minBy { values.size(it, column) }
            // An account's Other stays in its own column, or money moved between accounts would go round in a circle.
            val layer = smallest.layer
            val other = otherId(if (layer == FlowLayer.ACCOUNT) "${layer.key}-$column" else layer.key)
            val existing = nodes.firstOrNull { it.id == other }
            // Actual keeps its columns, and so their order, when the merge can't move anything.
            val kept = existing != null && !columns.padded(smallest) && alike(flow, smallest.id, existing.id)
            Crowded(smallest, other, if (kept) tried else emptyList()).takeIf { ordinary.size > 1 || existing != null }
        }
    }
}

/** Whether two nodes are linked to exactly the same others, and not to each other. */
private fun alike(
    flow: MoneyFlow,
    first: String,
    second: String,
): Boolean {
    val (out, into) = neighbours(flow, first)
    return second !in out && second !in into && neighbours(flow, second) == out to into
}

/** The nodes [id] pays into, and the ones that pay into it. */
private fun neighbours(
    flow: MoneyFlow,
    id: String,
): Pair<Set<String>, Set<String>> {
    val out = flow.links.filter { it.from == id }.map { it.to }
    val into = flow.links.filter { it.to == id }.map { it.from }
    return out.toSet() to into.toSet()
}

private const val ACCOUNT_SHARES = -1
private const val PERCENT = 100.0
