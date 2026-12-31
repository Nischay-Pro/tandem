package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualRelease

/**
 * Each node's percentage as Actual's Sankey card labels it, worked out before the card drops any columns: the node's value
 * over the sum of its column's values. A node in the first column is worth what flows out of it and any other node what
 * flows into it. From Actual 26.12, a node nothing flows into is worth what flows out of it, and all accounts share one
 * sum whatever their column. From 27.1 an income category is worth what it pays into accounts.
 */
internal fun sankeyShares(
    flow: MoneyFlow,
    release: ActualRelease,
): Map<String, Double> {
    val incoming = flow.links.groupBy { it.to }.mapValues { (_, links) -> links.sumOf { it.amount } }
    val outgoing = flow.links.groupBy { it.from }.mapValues { (_, links) -> links.sumOf { it.amount } }
    val latest = release.sankeyAccountShares
    val worth by lazy { FlowValues(flow) }
    val values =
        flow.nodes.associate { node ->
            val into = incoming[node.id] ?: 0L
            val root = flow.columns.getValue(node.id) == 0 || (latest && into == 0L)
            node.id to
                when {
                    release.sankeyGroupsByShare -> worth.share(node)
                    root -> outgoing[node.id] ?: 0L
                    else -> into
                }
        }
    val group = { node: FlowNode ->
        when {
            latest && node.layer == FlowLayer.ACCOUNT -> ACCOUNTS
            release.sankeyGroupsByShare -> worth.column(node)
            else -> flow.columns.getValue(node.id)
        }
    }
    val sums = flow.nodes.groupBy(group).mapValues { (_, nodes) -> nodes.sumOf { values.getValue(it.id) } }
    return flow.nodes.associate { node ->
        val sum = sums.getValue(group(node))
        // A budget view that took back more than it received has a negative sum, and Actual divides by it all the same.
        node.id to if (sum != 0L) values.getValue(node.id).toDouble() / sum else 0.0
    }
}

private const val ACCOUNTS = -1
