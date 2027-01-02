package app.tandemforactual.data.flow

import app.tandemforactual.data.counting.CountedRow
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlinx.serialization.json.JsonObject

/** What the cash flow chart starts from: each payee that paid you, or each income category. */
enum class CashFlowSource {
    PAYEES,
    INCOME_CATEGORIES,
}

internal class FlowCategory(
    val id: String,
    val name: String,
    val groupId: String,
    val groupName: String,
    val income: Boolean,
)

internal fun flowCategories(budget: FormulaBudget): Map<String, FlowCategory> = flowCategories(budget.categories, budget.groupNames)

internal fun flowCategories(
    categories: List<JsonObject>,
    groupNames: Map<String?, String?>,
): Map<String, FlowCategory> =
    categories
        .mapNotNull { json ->
            val id = json.field("id") ?: return@mapNotNull null
            val group = json.field("group_id").orEmpty()
            FlowCategory(id, json.field("name").orEmpty(), group, groupNames[group].orEmpty(), json.flag("is_income") == true)
        }.associateBy { it.id }

internal fun groupNode(category: FlowCategory): FlowNode =
    FlowNode(
        "group:${category.groupId}",
        FlowNodeKind.CATEGORY_GROUP,
        FlowLayer.CATEGORY_GROUP,
        category.groupName,
        category.groupId,
        negative = false,
        colorKey = "group:${category.groupId}",
        parts = emptyList(),
    )

internal fun categoryNode(category: FlowCategory): FlowNode =
    FlowNode(
        "category:${category.id}",
        FlowNodeKind.CATEGORY,
        FlowLayer.CATEGORY,
        category.name,
        category.id,
        negative = false,
        colorKey = "group:${category.groupId}",
        parts = emptyList(),
    )

internal fun incomeCategoryNode(category: FlowCategory): FlowNode =
    flowNode("category:${category.id}", FlowNodeKind.INCOME_CATEGORY, FlowLayer.INCOME_CATEGORY, category.name, category.id)

internal fun payeeNode(
    transaction: ReportTransaction?,
    noPayeeId: String,
): FlowNode = payeeNode(transaction?.payee, transaction?.names?.get("payee"), noPayeeId)

internal fun payeeNode(
    payee: String?,
    name: String?,
    noPayeeId: String,
): FlowNode =
    if (payee == null || name == null) {
        flowNode(noPayeeId, FlowNodeKind.NO_PAYEE, FlowLayer.PAYEE, "", null)
    } else {
        flowNode("payee:$payee", FlowNodeKind.PAYEE, FlowLayer.PAYEE, name, payee)
    }

/**
 * Where money came from and went, from [rows] the counting module counted: income from income categories and
 * uncategorized deposits, and spending by category after refunds. Income flows into one Income node that splits into
 * groups and their categories; what's left is Saved, and spending beyond income comes in as Overspent.
 */
fun cashFlowSankey(
    sources: CountingSources,
    rows: List<CountedRow>,
    source: CashFlowSource,
    maxNodes: Int,
): MoneyFlow {
    val groupNames = sources.groups.associate { it.field("id") to it.field("name") }
    val payeeNames = sources.payees.mapNotNull { payee -> payee.field("id")?.let { it to payee.field("name") } }.toMap()
    val tally = CashFlowTally(flowCategories(sources.categories, groupNames), payeeNames, source)
    rows.forEach(tally::add)
    val sourceLayer = if (source == CashFlowSource.PAYEES) FlowLayer.PAYEE else FlowLayer.INCOME_CATEGORY
    return cashFlowGraph(tally, sourceLayer, maxNodes)
}

private class CashFlowTally(
    private val categories: Map<String, FlowCategory>,
    private val payeeNames: Map<String, String?>,
    private val source: CashFlowSource,
) {
    val sources = LinkedHashMap<String, Pair<FlowNode, Long>>()
    val spending = LinkedHashMap<FlowCategory, Long>()

    /** The transactions behind each source node's id and each spending category's. */
    val entries = HashMap<String, MutableList<FlowEntry>>()

    private fun counted(
        key: String,
        row: CountedRow,
    ) {
        entries.getOrPut(key) { mutableListOf() } += FlowEntry(row.transaction.id, row.amountMinor)
    }

    fun add(row: CountedRow) {
        if (row.kind == FlowKind.UNCATEGORIZED_OUT) return
        val category = row.transaction.categoryId?.let(categories::get)
        if (row.kind == FlowKind.SPENDING) {
            category?.let {
                spending[it] = (spending[it] ?: 0L) - row.amountMinor
                counted(it.id, row)
            }
        } else {
            val node = sourceNode(row.transaction.payeeId, payeeNames, category, source)
            sources[node.id] = node to (sources[node.id]?.second ?: 0L) + row.amountMinor
            counted(node.id, row)
        }
    }
}

private fun cashFlowGraph(
    tally: CashFlowTally,
    sourceLayer: FlowLayer,
    maxNodes: Int,
): MoneyFlow {
    val graph = FlowGraph()
    val hub = graph.add(flowNode("income", FlowNodeKind.INCOME, FlowLayer.BUDGET, "", null))
    val earned = tally.sources.values.filter { it.second > 0L }
    val spent = tally.spending.filterValues { it > 0L }
    earned.forEach { (node, amount) -> graph.link(graph.add(node), hub, amount, tally.entries[node.id].orEmpty()) }
    spent.forEach { (category, amount) ->
        val group = graph.add(groupNode(category))
        val entries = tally.entries[category.id].orEmpty()
        graph.link(hub, group, amount, entries)
        graph.link(group, graph.add(categoryNode(category)), amount, entries)
    }
    val balance = earned.sumOf { it.second } - spent.values.sum()
    if (balance > 0L) graph.link(hub, graph.add(flowNode("saved", FlowNodeKind.SAVED, FlowLayer.CATEGORY_GROUP, "", null)), balance)
    if (balance < 0L) graph.link(graph.add(flowNode("overspent", FlowNodeKind.OVERSPENT, sourceLayer, "", null)), hub, -balance)
    graph.clean()
    graph.groupOther(maxNodes, perGroup = true)
    graph.sort(FlowSort.PER_GROUP, emptyList())
    return graph.toFlow()
}

private fun sourceNode(
    payee: String?,
    payeeNames: Map<String, String?>,
    category: FlowCategory?,
    source: CashFlowSource,
): FlowNode =
    when {
        source == CashFlowSource.PAYEES -> payeeNode(payee, payee?.let(payeeNames::get), "no-payee")
        category == null -> flowNode("uncategorized", FlowNodeKind.UNCATEGORIZED, FlowLayer.INCOME_CATEGORY, "", null)
        else -> incomeCategoryNode(category)
    }
