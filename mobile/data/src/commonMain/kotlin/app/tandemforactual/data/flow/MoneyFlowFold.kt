package app.tandemforactual.data.flow

/**
 * [flow] as a chart shows it: nodes worth less than [minShare] of its total folded into their Other, where two or more
 * share one or it already exists, so every bar is thick enough to label. Totals and every other node stay as they were.
 */
fun foldThinNodes(
    flow: MoneyFlow,
    minShare: Double,
    perGroup: Boolean,
): MoneyFlow {
    val graph = FlowGraph()
    flow.nodes.forEach(graph::add)
    flow.links.forEach { graph.link(it.from, it.to, it.amount) }
    graph.shares.putAll(flow.shares)
    graph.groupOther(Int.MAX_VALUE, perGroup, (flow.total * minShare).toLong())
    return graph.toFlow()
}
