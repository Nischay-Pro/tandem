package app.tandemforactual.data.flow

/** A node, or an empty slot Actual adds to line its columns up, which takes height like a node. */
private class Slot(
    val id: String,
    val layer: FlowLayer,
)

/**
 * The column Actual 27.1 puts each node in: one past the furthest node feeding it, once a node with nothing before it, in
 * a layer where others have something, has been pushed right by one empty slot per earlier layer, and every category group
 * past the last account, empty group slots included. [heights] counts the nodes and empty slots of each column once only [layers] are kept.
 */
internal class SankeyColumns(
    flow: MoneyFlow,
    layers: ClosedRange<FlowLayer> = FlowLayer.PAYEE..FlowLayer.CATEGORY,
) {
    private val slots = flow.nodes.map { Slot(it.id, it.layer) }.toMutableList()
    private val links = flow.links.map { it.from to it.to }.toMutableList()
    private val columns: Map<String, Int>
    private val besideEmpty: Set<String>
    val heights: Map<Int, Int>

    init {
        addEmptySlots(flow)
        pushGroupsPastAccounts(flow)
        val kept = slots.filter { it.layer in layers }
        val ids = kept.map { it.id }.toSet()
        val joined = links.filter { it.first in ids && it.second in ids }
        columns = depths(kept, joined)
        val real = flow.nodes.map { it.id }.toSet()
        besideEmpty = joined.flatMap { (from, to) -> listOfNotNull(to.takeIf { from !in real }, from.takeIf { to !in real }) }.toSet()
        heights = kept.groupingBy { columns.getValue(it.id) }.eachCount()
    }

    fun of(node: FlowNode): Int = columns.getValue(node.id)

    /** Whether an empty slot feeds [node] or is fed by it. */
    fun padded(node: FlowNode): Boolean = node.id in besideEmpty

    private fun addEmptySlots(flow: MoneyFlow) {
        val active =
            flow.nodes
                .map { it.layer }
                .distinct()
                .sorted()
        val into = flow.links.map { it.to }.toSet()
        val out = flow.links.map { it.from }.toSet()
        val fed = layersOf(flow, into)
        val feeding = layersOf(flow, out)
        flow.nodes.forEach { node ->
            val index = active.indexOf(node.layer)
            if (node.id !in into && node.layer in fed) {
                chain(node.id, active.subList(0, index).asReversed()) { slot, next -> slot to next }
            }
            if (node.id !in out && node.layer in feeding) {
                chain(node.id, active.subList(index + 1, active.size)) { slot, previous -> previous to slot }
            }
        }
    }

    /** Adds a line of empty slots, one for each of [layers], going away from [id]. */
    private fun chain(
        id: String,
        layers: List<FlowLayer>,
        link: (String, String) -> Pair<String, String>,
    ) {
        var last = id
        layers.forEach { layer ->
            val slot = Slot("$id~${layer.key}", layer)
            slots.add(slot)
            links.add(link(slot.id, last))
            last = slot.id
        }
    }

    private fun pushGroupsPastAccounts(flow: MoneyFlow) {
        var depths = depths(slots, links)
        val last = flow.nodes.filter { it.layer == FlowLayer.ACCOUNT }.maxOfOrNull { depths.getValue(it.id) } ?: return
        // Actual pushes the empty slots standing where a group would be too.
        slots.filter { it.layer == FlowLayer.CATEGORY_GROUP }.forEach { group ->
            var column = depths.getValue(group.id)
            var parent = links.filter { it.second == group.id }.maxByOrNull { depths.getValue(it.first) }?.first
            while (parent != null && column <= last) {
                val slot = Slot("${group.id}~$column", FlowLayer.ACCOUNT)
                slots.add(slot)
                links.add(parent to slot.id)
                links.add(slot.id to group.id)
                depths = depths(slots, links)
                column = depths.getValue(group.id)
                parent = slot.id
            }
        }
    }
}

private fun layersOf(
    flow: MoneyFlow,
    ids: Set<String>,
): Set<FlowLayer> =
    flow.nodes
        .filter { it.id in ids }
        .map { it.layer }
        .toSet()

/** Each slot's longest way from a slot nothing feeds, giving up after as many passes as there are slots. */
private fun depths(
    slots: List<Slot>,
    links: List<Pair<String, String>>,
): Map<String, Int> {
    val depths = HashMap<String, Int>()
    slots.forEach { depths[it.id] = 0 }
    var passes = 0
    var changed = true
    while (changed && passes < slots.size) {
        changed = false
        links.forEach { (from, to) ->
            val next = depths.getValue(from) + 1
            if (next > depths.getValue(to)) {
                depths[to] = next
                changed = true
            }
        }
        passes++
    }
    return depths
}
