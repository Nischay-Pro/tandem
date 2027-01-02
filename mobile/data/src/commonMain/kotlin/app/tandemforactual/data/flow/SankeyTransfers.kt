package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.ReportTransaction
import kotlin.math.abs

/**
 * A band Actual draws from one account to another for the transfers between them: [from] and [to] are a leg in each,
 * [sent] every leg the first account has with the other, and [received] the other's.
 */
internal class TransferBand(
    val from: ReportTransaction,
    val to: ReportTransaction,
    val amount: Long,
    val sent: List<FlowEntry>,
    val received: List<FlowEntry>,
)

/** A card's transfer bands, and whether Actual would show transfers that it can't draw because they go round in a circle. */
internal class SankeyTransfers(
    val bands: List<TransferBand>,
    val leftOut: Boolean,
)

private typealias TransferGraph = LinkedHashMap<String, LinkedHashMap<String, Long>>

/**
 * Actual's transfer bands for a spent card that shows transfers between separate accounts: transfers in on-budget
 * accounts whose both legs match the card's filters. Actual 26.11 nets each pair of accounts, and fails to draw a card
 * whose pairs go round in a circle, so Tandem leaves those transfers out and says so. From Actual 26.12, transfers that
 * go round in a circle cancel out first.
 */
internal fun sankeyTransfers(
    meta: SankeyCardMeta,
    transactions: List<ReportTransaction>,
    release: ActualRelease,
): SankeyTransfers {
    if (meta.mode != SankeyMode.SPENT || !meta.showTransfers || meta.groupAccounts) return SankeyTransfers(emptyList(), false)
    val legs = transactions.filter { it.transferId != null && it.accountOffBudget != true && it.names["account"] != null }
    val byId = legs.filter { it.id != null }.associateBy { it.id }
    val moves =
        legs.mapNotNull { from -> byId[from.transferId]?.let { from to it } }.filter { (from, to) ->
            from.account.orEmpty() <= to.account.orEmpty()
        }
    val sample = legs.associateBy { it.account.orEmpty() }
    val edges = if (release.sankeyPayeePaths) netTransfers(moves) else pairTransfers(moves)
    if (!release.sankeyPayeePaths && TransferCycles(edges.toGraph()).find() != null) {
        return SankeyTransfers(emptyList(), meta.layerFrom <= FlowLayer.ACCOUNT && meta.layerTo >= FlowLayer.ACCOUNT)
    }
    val between = legs.groupBy { it.account.orEmpty() to byId[it.transferId]?.account.orEmpty() }

    fun entries(
        account: String,
        other: String,
    ) = between[account to other].orEmpty().map { FlowEntry(it.id, it.amount) }

    val bands =
        edges.map { (from, to, amount) ->
            TransferBand(sample.getValue(from), sample.getValue(to), amount, entries(from, to), entries(to, from))
        }
    return SankeyTransfers(bands, false)
}

/** Actual 26.12's `aggregateTransferPairs`: money moved from each account to each other one, cycles cancelled, in id order. */
private fun netTransfers(moves: List<Pair<ReportTransaction, ReportTransaction>>): List<Triple<String, String, Long>> {
    val graph = TransferGraph()
    moves.forEach { (from, to) ->
        val source = if (from.amount < 0L) from.account.orEmpty() else to.account.orEmpty()
        val target = if (source == from.account) to.account.orEmpty() else from.account.orEmpty()
        if (source != target && from.amount != 0L) {
            val children = graph.getOrPut(source) { LinkedHashMap() }
            children[target] = (children[target] ?: 0L) + abs(from.amount)
        }
    }
    cancelCycles(graph)
    return graph
        .flatMap { (from, children) -> children.map { (to, amount) -> Triple(from, to, amount) } }
        .sortedWith(compareBy({ it.first }, { it.second }))
}

/** Actual 26.11's `aggregateTransferPairs`: transfers netted between each pair of accounts, from the one that sent more. */
private fun pairTransfers(moves: List<Pair<ReportTransaction, ReportTransaction>>): List<Triple<String, String, Long>> {
    val pairs = LinkedHashMap<Pair<String, String>, Long>()
    moves.forEach { (from, to) ->
        val pair = from.account.orEmpty() to to.account.orEmpty()
        val source = if (from.amount < 0L) pair.first else pair.second
        val moved = if (source == pair.first) abs(from.amount) else -abs(from.amount)
        pairs[pair] = (pairs[pair] ?: 0L) + moved
    }
    return pairs.filterValues { it != 0L }.map { (pair, amount) ->
        if (amount > 0L) Triple(pair.first, pair.second, amount) else Triple(pair.second, pair.first, -amount)
    }
}

private fun List<Triple<String, String, Long>>.toGraph(): TransferGraph {
    val graph = TransferGraph()
    forEach { (from, to, amount) -> graph.getOrPut(from) { LinkedHashMap() }[to] = amount }
    return graph
}

/** Actual 26.12's `cancelTransferCycles`: takes each cycle's smallest amount off every step of it until none is left. */
private fun cancelCycles(graph: TransferGraph) {
    var cycle = TransferCycles(graph).find()
    while (cycle != null) {
        val amount = cycle.minOf { (from, to) -> graph.getValue(from).getValue(to) }
        cycle.forEach { (from, to) ->
            val children = graph.getValue(from)
            val left = children.getValue(to) - amount
            if (left > 0L) children[to] = left else children.remove(to)
            if (children.isEmpty()) graph.remove(from)
        }
        cycle = TransferCycles(graph).find()
    }
}

/** Actual 26.12's `findDirectedCycle`: the first cycle a depth-first search finds, taking accounts in id order. */
private class TransferCycles(
    private val graph: TransferGraph,
) {
    private val done = HashSet<String>()
    private val path = mutableListOf<String>()

    fun find(): List<Pair<String, String>>? = graph.keys.sorted().firstNotNullOfOrNull { if (it in done) null else visit(it) }

    private fun visit(node: String): List<Pair<String, String>>? {
        path += node
        val cycle =
            graph[node]?.keys?.sorted().orEmpty().firstNotNullOfOrNull { child ->
                when (child) {
                    in done -> null
                    in path -> path.subList(path.indexOf(child), path.size).zipWithNext() + (node to child)
                    else -> visit(child)
                }
            }
        path.removeAt(path.lastIndex)
        done += node
        return cycle
    }
}
