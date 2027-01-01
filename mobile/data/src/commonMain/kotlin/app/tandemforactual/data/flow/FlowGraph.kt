package app.tandemforactual.data.flow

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
    private val entries = HashMap<Pair<String, String>, Pair<MutableList<FlowEntry>, MutableList<FlowEntry>>>()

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
        sent: List<FlowEntry> = emptyList(),
        received: List<FlowEntry> = sent,
    ) {
        links[from to to] = (links[from to to] ?: 0L) + amount
        val held = entries.getOrPut(from to to) { mutableListOf<FlowEntry>() to mutableListOf() }
        held.first += sent
        held.second += received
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
        entries.keys.retainAll(links.keys)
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
        val moved = touching.associate { it.first to entries.remove(it.first) }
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
            val held = moved[key]
            if (from != to) link(from, to, value, held?.first.orEmpty(), held?.second.orEmpty())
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
        MoneyFlow(
            nodes.values.toList(),
            links.map { (key, amount) -> FlowLink(key.first, key.second, amount) },
            shares.toMap(),
            links.keys.associateWith { key -> entries.getValue(key).let { FlowEntries(it.first.toList(), it.second.toList()) } },
        )

    /** Adds all of [flow], its transactions too. */
    fun add(flow: MoneyFlow) {
        flow.nodes.forEach(::add)
        flow.links.forEach { link ->
            val held = flow.entries(link)
            link(link.from, link.to, link.amount, held?.sent.orEmpty(), held?.received.orEmpty())
        }
        shares.putAll(flow.shares)
    }
}

private val PINNED_LAST =
    listOf(
        setOf(FlowNodeKind.TO_BUDGET, FlowNodeKind.SAVED),
        setOf(FlowNodeKind.OVERSPENT),
        setOf(FlowNodeKind.FOR_MONTH),
        setOf(FlowNodeKind.FROM_MONTH),
    )

private fun pin(node: FlowNode): Int = if (node.negative) -1 else PINNED_LAST.indexOfFirst { node.kind in it } + 1
