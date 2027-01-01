package app.tandemforactual.data.flow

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

enum class FlowFilterField {
    PAYEE,
    CATEGORY,
    ACCOUNT,
    CATEGORY_GROUP,
    INCOME,
    SPENDING,
}

/** One filter that finds the transactions behind a node or band: any of [ids], or none for the income and spending totals. */
data class FlowFilter(
    val field: FlowFilterField,
    val ids: List<String>,
    val name: String,
)

/** A finished money flow: its nodes in column order, the links between them, and any node shares worked out beforehand. */
class MoneyFlow(
    val nodes: List<FlowNode>,
    val links: List<FlowLink>,
    val shares: Map<String, Double> = emptyMap(),
    private val filtersSkipNoPayee: Boolean = false,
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

    /** The filters that find a node's transactions, or null when it isn't a record, an Other of records or the income total. */
    fun filters(node: FlowNode): List<FlowFilter>? {
        if (node.kind == FlowNodeKind.INCOME) return listOf(FlowFilter(FlowFilterField.INCOME, emptyList(), ""))
        if (node.kind == FlowNodeKind.OTHER) {
            val parts = node.parts.filterNot { filtersSkipNoPayee && it.kind == FlowNodeKind.NO_PAYEE }
            val field =
                parts
                    .map { recordField(it.kind) }
                    .distinct()
                    .singleOrNull() ?: return null
            val ids = parts.map { it.recordId ?: return null }
            return listOf(FlowFilter(field, ids, parts.joinToString { it.name }))
        }
        val id = node.recordId ?: return null
        val field = recordField(node.kind) ?: return null
        return listOf(FlowFilter(field, listOf(id), node.name))
    }

    /**
     * A band's transactions: both ends' filters, when each end is either a record or a total every transaction passes,
     * and the two ends are different kinds of record, so a transfer between accounts has none.
     */
    fun filters(link: FlowLink): List<FlowFilter>? {
        val ends = listOf(byId.getValue(link.from), byId.getValue(link.to)).filter { it.kind !in HUB_KINDS }
        val filters = ends.map { filters(it) ?: return null }.flatten()
        return filters.takeIf { it.map(FlowFilter::field).distinct().size == it.size }?.ifEmpty { null }
    }
}

private fun recordField(kind: FlowNodeKind): FlowFilterField? =
    when (kind) {
        FlowNodeKind.PAYEE -> FlowFilterField.PAYEE
        FlowNodeKind.INCOME_CATEGORY, FlowNodeKind.CATEGORY, FlowNodeKind.FROM_CATEGORY -> FlowFilterField.CATEGORY
        FlowNodeKind.ACCOUNT -> FlowFilterField.ACCOUNT
        FlowNodeKind.CATEGORY_GROUP -> FlowFilterField.CATEGORY_GROUP
        else -> null
    }

private val HUB_KINDS = setOf(FlowNodeKind.INCOME, FlowNodeKind.ALL_ACCOUNTS, FlowNodeKind.AVAILABLE_FUNDS, FlowNodeKind.BUDGETED)
private val SAVED_KINDS = setOf(FlowNodeKind.SAVED, FlowNodeKind.TO_BUDGET, FlowNodeKind.FOR_MONTH)
private val NEGATIVE_KINDS = setOf(FlowNodeKind.OVERSPENT, FlowNodeKind.OVERBUDGETED)
private val GROUPABLE_KINDS =
    setOf(
        FlowNodeKind.PAYEE,
        FlowNodeKind.NO_PAYEE,
        FlowNodeKind.UNCATEGORIZED,
        FlowNodeKind.INCOME_CATEGORY,
        FlowNodeKind.ACCOUNT,
        FlowNodeKind.CATEGORY_GROUP,
        FlowNodeKind.CATEGORY,
    )
private const val OTHER_SUFFIX = "__other"

/** The id of the Other node that [name], a column or a group, folds into. */
internal fun otherId(name: String): String = name + OTHER_SUFFIX

internal val FlowNode.groupable get() = kind in GROUPABLE_KINDS && !negative

/** A node with nothing but its identity: totals, accounts and the like. */
internal fun flowNode(
    id: String,
    kind: FlowNodeKind,
    layer: FlowLayer,
    name: String,
    recordId: String?,
): FlowNode = FlowNode(id, kind, layer, name, recordId, negative = false, colorKey = null, parts = emptyList())

/** A money flow being built: nodes in the order they were added and links summed by their two ends. */
internal class FlowGraph {
    private val nodes = LinkedHashMap<String, FlowNode>()
    private val links = LinkedHashMap<Pair<String, String>, Long>()

    /** Node shares worked out for the flow, which an Other adds up from the nodes folded into it. */
    val shares = HashMap<String, Double>()

    fun add(node: FlowNode): String = nodes.getOrPut(node.id) { node }.id

    /** Gives [id] the name [name] unless it already goes by [label]. */
    fun rename(
        id: String,
        label: String,
        name: String,
    ) {
        nodes[id]?.takeIf { it.name != label }?.let { nodes[id] = it.copy(name = name) }
    }

    fun link(
        from: String,
        to: String,
        amount: Long,
    ) {
        links[from to to] = (links[from to to] ?: 0L) + amount
    }

    private fun value(id: String): Long {
        var into = 0L
        var out = 0L
        links.forEach { (key, amount) ->
            if (key.second == id) into += amount
            if (key.first == id) out += amount
        }
        return maxOf(into, out)
    }

    /**
     * Drops empty links, negative ones too unless [keepDeficits], and the nodes they leave unconnected. Actual 27.1 counts
     * a budget view's negative links until it draws them.
     */
    fun clean(keepDeficits: Boolean = false) {
        links.entries.removeAll { it.value == 0L || (!keepDeficits && it.value < 0L) }
        val used = links.keys.flatMap { listOf(it.first, it.second) }.toSet()
        nodes.keys.retainAll(used)
    }

    /**
     * Folds the smallest nodes of each column into Other until no column has more than [topN] ordinary and Other nodes,
     * and folds nodes worth less than [minValue] when they share their Other with another such node or an existing one.
     */
    fun groupOther(
        topN: Int,
        perGroup: Boolean,
        minValue: Long = 0L,
    ) {
        fun otherOf(node: FlowNode) = otherId((if (perGroup) anchor(node) else null) ?: node.layer.key)

        FlowLayer.entries.forEach { layer ->
            while (true) {
                val column = nodes.values.filter { it.layer == layer }
                val ordinary = column.filter { it.groupable }
                val bySize = ordinary.sortedBy { value(it.id) }
                val thin = bySize.filter { value(it.id) < minValue }
                val crowded = ordinary.size + column.count { it.kind == FlowNodeKind.OTHER } > topN
                val next =
                    if (crowded) {
                        bySize.firstOrNull()
                    } else {
                        thin.firstOrNull { node ->
                            val other = otherOf(node)
                            other in nodes || thin.any { it != node && otherOf(it) == other }
                        }
                    }
                next ?: break
                moveToOther(next, otherOf(next), inPlace = true)
            }
        }
    }

    /**
     * Folds [node] into the Other node [otherId]. A new one takes the node's place when [inPlace], and otherwise goes
     * last, as in Actual 27.1, whose height limit works through the columns in the order their nodes were added.
     */
    fun moveToOther(
        node: FlowNode,
        otherId: String,
        inPlace: Boolean,
    ) {
        val amount = value(node.id)
        val other = nodes[otherId] ?: flowNode(otherId, FlowNodeKind.OTHER, node.layer, "", null)
        val touching = links.entries.filter { it.key.first == node.id || it.key.second == node.id }.map { it.key to it.value }
        touching.forEach { links.remove(it.first) }
        val grouped = other.copy(parts = other.parts + FlowPart(node.kind, node.name, amount, node.recordId))
        shares.remove(node.id)?.let { shares[otherId] = (shares[otherId] ?: 0.0) + it }
        val place = if (inPlace && otherId !in nodes) node.id else otherId
        val order = nodes.values.map { if (it.id == place) grouped else it }.filter { it.id != node.id }
        nodes.clear()
        order.forEach { nodes[it.id] = it }
        nodes[otherId] = grouped
        touching.forEach { (key, value) ->
            val from = key.first.takeIf { it != node.id } ?: otherId
            val to = key.second.takeIf { it != node.id } ?: otherId
            if (from != to) link(from, to, value)
        }
    }

    /** The group a category sits under, or the income category a payee pays into, which per-group sorting keeps it beside. */
    private fun anchor(node: FlowNode): String? =
        when (node.layer) {
            FlowLayer.CATEGORY -> {
                links.keys
                    .firstOrNull { it.second == node.id && nodes[it.first]?.layer == FlowLayer.CATEGORY_GROUP }
                    ?.first
            }

            FlowLayer.PAYEE -> {
                links.keys
                    .firstOrNull { it.first == node.id && nodes[it.second]?.layer == FlowLayer.INCOME_CATEGORY }
                    ?.second
            }

            else -> {
                null
            }
        }

    /**
     * Orders each column: negative nodes first, then by [sort], Other after its siblings and the leftover totals last.
     * With [othersLast], Other goes below everything, the leftover totals too.
     */
    fun sort(
        sort: FlowSort,
        budgetOrder: List<String>,
        othersLast: Boolean = false,
    ) {
        val values = nodes.keys.associateWith(::value)
        val byValue =
            nodes.values
                .sortedByDescending { values.getValue(it.id) }
                .withIndex()
                .associate { it.value.id to it.index }
        val positions = budgetOrder.withIndex().associate { it.value to it.index }
        val anchors = nodes.values.associate { it.id to anchor(it) }

        fun rank(id: String): Int =
            if (sort == FlowSort.BUDGET_ORDER) positions[id] ?: (budgetOrder.size + (byValue[id] ?: 0)) else byValue[id] ?: 0

        val sorted =
            nodes.values.sortedWith(
                compareBy<FlowNode>(
                    { othersLast && it.kind == FlowNodeKind.OTHER },
                    { pin(it) },
                    { node -> if (sort == FlowSort.GLOBAL) 0 else anchors[node.id]?.let(::rank) ?: Int.MAX_VALUE },
                    { it.kind == FlowNodeKind.OTHER },
                    { rank(it.id) },
                ),
            )
        nodes.clear()
        sorted.forEach { nodes[it.id] = it }
    }

    /** Keeps the columns from [from] to [to] and the links between them. */
    fun keepLayers(
        from: FlowLayer,
        to: FlowLayer,
    ) {
        nodes.values.removeAll { it.layer < from || it.layer > to }
        links.keys.removeAll { it.first !in nodes || it.second !in nodes }
        clean()
    }

    fun toFlow(): MoneyFlow =
        MoneyFlow(nodes.values.toList(), links.map { (key, amount) -> FlowLink(key.first, key.second, amount) }, shares.toMap())
}

private val PINNED_LAST =
    listOf(
        setOf(FlowNodeKind.TO_BUDGET, FlowNodeKind.SAVED),
        setOf(FlowNodeKind.OVERSPENT),
        setOf(FlowNodeKind.FOR_MONTH),
        setOf(FlowNodeKind.FROM_MONTH),
    )

private fun pin(node: FlowNode): Int = if (node.negative) -1 else PINNED_LAST.indexOfFirst { node.kind in it } + 1
