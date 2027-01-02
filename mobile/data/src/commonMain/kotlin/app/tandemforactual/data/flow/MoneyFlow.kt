package app.tandemforactual.data.flow

import kotlin.math.abs

/** The columns a money flow can have, left to right, as Actual's Sankey report names its layers. */
enum class FlowLayer(
    val key: String,
) {
    PAYEE("payee"),
    INCOME_CATEGORY("income_category"),
    ACCOUNT("account"),
    BUDGET("budget"),
    CATEGORY_GROUP("category_group"),
    CATEGORY("category"),
}

/** What a node stands for, which picks its label, its colour and what tapping it opens. */
enum class FlowNodeKind {
    PAYEE,
    NO_PAYEE,
    UNCATEGORIZED,
    INCOME_CATEGORY,
    ACCOUNT,
    ALL_ACCOUNTS,
    INCOME,
    AVAILABLE_FUNDS,
    BUDGETED,
    CATEGORY_GROUP,
    CATEGORY,
    SAVED,
    OVERSPENT,
    TO_BUDGET,
    OVERBUDGETED,
    FROM_CATEGORY,
    FROM_MONTH,
    FOR_MONTH,
    OTHER,
}

/** The colour role of a node or band: money coming in, a hub it passes through, one of the spending series, and so on. */
enum class FlowTone {
    INCOME,
    HUB,
    SERIES,
    SAVED,
    NEGATIVE,
    OTHER,
}

/** How nodes are ordered within a column. */
enum class FlowSort {
    PER_GROUP,
    GLOBAL,
    BUDGET_ORDER,
}

/** One of the small nodes folded into an Other node. */
data class FlowPart(
    val kind: FlowNodeKind,
    val name: String,
    val amount: Long,
    val recordId: String?,
)

/** A node: a payee, category, account or one of the totals money passes through. [name] is empty for totals. */
data class FlowNode(
    val id: String,
    val kind: FlowNodeKind,
    val layer: FlowLayer,
    val name: String,
    val recordId: String?,
    val negative: Boolean,
    val colorKey: String?,
    val parts: List<FlowPart>,
)

/** Money moving from one node to the next, in minor units. */
data class FlowLink(
    val from: String,
    val to: String,
    val amount: Long,
)

/** The transactions that add up to an amount of a flow, [name] naming what they're for; empty for a total. */
data class FlowDrill(
    val ids: List<String>,
    val name: String,
)

/** A transaction counted in a link and the [amount] it adds there. */
class FlowEntry(
    val id: String?,
    val amount: Long,
)

/** The transactions behind a link, as they read where the money leaves and where it arrives. */
class FlowEntries(
    val sent: List<FlowEntry>,
    val received: List<FlowEntry>,
)

/** An account's money in and out, and the transactions behind each when they add up to it. */
class FlowSides(
    val into: Long,
    val out: Long,
    val intoDrill: FlowDrill?,
    val outDrill: FlowDrill?,
)

/** A finished money flow: its nodes in column order, the links between them, and any node shares worked out beforehand. */
class MoneyFlow(
    val nodes: List<FlowNode>,
    val links: List<FlowLink>,
    val shares: Map<String, Double> = emptyMap(),
    private val entries: Map<Pair<String, String>, FlowEntries> = emptyMap(),
    /** Each account node's money in and out, which Actual 27.1 shows beside it. */
    val sides: Map<String, FlowSides> = emptyMap(),
) {
    private val byId = nodes.associateBy { it.id }
    private val incoming = links.groupBy { it.to }.mapValues { (_, links) -> links.sumOf { it.amount } }
    private val outgoing = links.groupBy { it.from }.mapValues { (_, links) -> links.sumOf { it.amount } }
    private val colorKeys =
        nodes
            .mapNotNull { it.colorKey }
            .distinct()
            .withIndex()
            .associate { it.value to it.index }

    /** Each node's column, left to right, and how many columns there are. */
    val columns: Map<String, Int> = flowColumnIndex(nodes, links)
    val columnCount: Int = (columns.values.maxOrNull() ?: -1) + 1

    /** The largest amount any column carries, which every share is a part of. */
    val total: Long = nodes.groupBy { it.layer }.values.maxOfOrNull { column -> column.sumOf { value(it.id) } } ?: 0L

    fun node(id: String): FlowNode? = byId[id]

    /** A node's size: the larger of what flows in and what flows out. */
    fun value(id: String): Long = maxOf(incoming[id] ?: 0L, outgoing[id] ?: 0L)

    /** The share a node's percentage label shows: the one worked out for it, such as Actual's, or else its part of [total]. */
    fun share(id: String): Double = shares[id] ?: if (total > 0L) value(id).toDouble() / total else 0.0

    fun tone(node: FlowNode): FlowTone =
        when {
            node.kind == FlowNodeKind.OTHER -> FlowTone.OTHER
            node.negative || node.kind in NEGATIVE_KINDS -> FlowTone.NEGATIVE
            node.kind in HUB_KINDS -> FlowTone.HUB
            node.kind in SAVED_KINDS -> FlowTone.SAVED
            node.colorKey != null -> FlowTone.SERIES
            else -> FlowTone.INCOME
        }

    /** Which of the chart's series colours a node uses, by the order its group or account first appears. */
    fun colorIndex(node: FlowNode): Int = node.colorKey?.let(colorKeys::get) ?: 0

    fun entries(link: FlowLink): FlowEntries? = entries[link.from to link.to]

    /** The transactions that add up to a node's amount, or null when it isn't made of transactions alone. */
    fun drill(node: FlowNode): FlowDrill? {
        val amount = value(node.id)
        val name = node.name.ifEmpty { node.parts.joinToString { it.name } }
        val into = links.filter { it.to == node.id }
        val out = links.filter { it.from == node.id }
        return drill(into, amount, name, FlowEntries::received) ?: drill(out, amount, name, FlowEntries::sent)
    }

    /** The transactions that add up to a band's amount. */
    fun drill(link: FlowLink): FlowDrill? {
        val names = listOf(link.from, link.to).mapNotNull { byId[it]?.name?.ifEmpty { null } }
        return drill(listOf(link), link.amount, names.joinToString(), FlowEntries::sent)
    }

    /** The transactions that add up to [amount] of money carried by [through], or null when they don't. */
    fun drill(
        through: List<FlowLink>,
        amount: Long,
        name: String = "",
        side: (FlowEntries) -> List<FlowEntry> = FlowEntries::sent,
    ): FlowDrill? {
        val found = through.flatMap { link -> entries[link.from to link.to]?.let(side).orEmpty() }
        val ids = found.mapNotNull { it.id }
        val whole = ids.isNotEmpty() && ids.size == found.size && abs(found.sumOf { it.amount }) == amount
        return FlowDrill(ids, name).takeIf { whole }
    }

    /** This flow with each account node's money in and out. */
    fun withAccountSides(): MoneyFlow {
        val accounts =
            nodes.filter { it.layer == FlowLayer.ACCOUNT && it.kind in ACCOUNT_KINDS }.associate { node ->
                val into = links.filter { it.to == node.id }
                val out = links.filter { it.from == node.id }
                val received = into.sumOf { it.amount }
                val sent = out.sumOf { it.amount }
                node.id to
                    FlowSides(
                        received,
                        sent,
                        drill(into, received, node.name, FlowEntries::received),
                        drill(out, sent, node.name, FlowEntries::sent),
                    )
            }
        return MoneyFlow(nodes, links, shares, entries, accounts)
    }

    /** This flow keeping [accounts] worked out before columns or small nodes were dropped. */
    fun keeping(accounts: Map<String, FlowSides>): MoneyFlow = MoneyFlow(nodes, links, shares, entries, accounts)
}

private val HUB_KINDS = setOf(FlowNodeKind.INCOME, FlowNodeKind.ALL_ACCOUNTS, FlowNodeKind.AVAILABLE_FUNDS, FlowNodeKind.BUDGETED)
private val ACCOUNT_KINDS = setOf(FlowNodeKind.ACCOUNT, FlowNodeKind.ALL_ACCOUNTS, FlowNodeKind.OTHER)
private val SAVED_KINDS = setOf(FlowNodeKind.SAVED, FlowNodeKind.TO_BUDGET, FlowNodeKind.FOR_MONTH)
private val NEGATIVE_KINDS = setOf(FlowNodeKind.OVERSPENT, FlowNodeKind.OVERBUDGETED)
internal val GROUPABLE_KINDS =
    setOf(
        FlowNodeKind.PAYEE,
        FlowNodeKind.NO_PAYEE,
        FlowNodeKind.UNCATEGORIZED,
        FlowNodeKind.INCOME_CATEGORY,
        FlowNodeKind.ACCOUNT,
        FlowNodeKind.CATEGORY_GROUP,
        FlowNodeKind.CATEGORY,
    )
