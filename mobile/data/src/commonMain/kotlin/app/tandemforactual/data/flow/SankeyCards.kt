package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportConditions
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.UnsupportedFilterException
import app.tandemforactual.data.formula.amount
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** What a Sankey card shows: money as spent from accounts, or as budgeted into categories. */
enum class SankeyMode {
    SPENT,
    BUDGETED,
}

/**
 * A Sankey card worked out: its flow, or null when it uses a filter Tandem can't apply, the months its subtitle names,
 * the days its figures come from, and whether it leaves out transfers between accounts that Actual 26.11 can't draw.
 */
data class SankeyCard(
    val meta: SankeyCardMeta,
    val flow: MoneyFlow?,
    val startMonth: String,
    val endMonth: String,
    val fromDate: String,
    val throughDate: String,
    val transfersLeftOut: Boolean = false,
    /** Whether the small nodes are already grouped as Actual groups them, so the chart must show every node it has. */
    val groupedByShare: Boolean,
)

/** A Sankey card over this budget, at most [maxNodes] nodes to a column, as the [release] of Actual the server runs draws it. */
fun sankeyCard(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    maxNodes: Int,
    release: ActualRelease,
): SankeyCard {
    val range = sankeyRange(meta, budget)
    val built =
        try {
            if (meta.mode == SankeyMode.SPENT) spentGraph(meta, budget, range, release) else budgetedGraph(meta, budget, range) to false
        } catch (_: UnsupportedFilterException) {
            null
        }
    val byShare = release.sankeyGroupsByShare
    val flow =
        built?.first?.run {
            clean(keepDeficits = byShare)
            if (byShare) {
                groupByShare(meta, maxNodes)
            } else {
                groupOther(minOf(meta.topN, maxNodes), perGroup = meta.sort != FlowSort.GLOBAL)
            }
            sort(meta.sort, budgetOrder(budget), othersLast = byShare)
            shares.putAll(sankeyShares(toFlow(), release))
            // An account's money in and out counts the columns the card leaves out too.
            val sides = toFlow().withAccountSides().sides
            keepLayers(meta.layerFrom, meta.layerTo)
            toFlow().run { keeping(sides.filterKeys { node(it) != null }) }
        }
    return SankeyCard(meta, flow, range.startMonth, range.endMonth, range.firstDay, range.lastDay, built?.second == true, byShare)
}

/** Groups and categories in the order the budget shows them, from the latest month that lists them. */
internal fun budgetOrder(budget: FormulaBudget): List<String> =
    budget.monthRecords
        .filter { monthGroups(it).isNotEmpty() }
        .maxByOrNull { it.field("month").orEmpty() }
        ?.let(::monthGroups)
        .orEmpty()
        .flatMap { group -> listOf("group:${group.field("id")}") + group.categories().map { "category:${it.field("id")}" } }

private fun monthGroups(month: JsonObject): List<JsonObject> =
    (month["categoryGroups"] as? JsonArray).orEmpty().mapNotNull {
        it as? JsonObject
    }

private fun JsonObject.categories(): List<JsonObject> = (this["categories"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

private class BudgetLine(
    val category: FlowCategory,
    var budgeted: Long,
    var received: Long,
)

/** The on-budget transactions in [range] by category, which a budget view's received amounts are made of. */
private fun receipts(
    budget: FormulaBudget,
    range: SankeyRange,
): Map<String?, List<FlowEntry>> =
    budget.transactions
        .filter { it.date >= range.firstDay && it.date <= range.lastDay && it.accountOffBudget != true }
        .groupBy({ it.category }) { FlowEntry(it.id, it.amount) }

/** Budgeted view: income categories into the funds available, then into what was budgeted, like Actual's budget graph. */
private fun budgetedGraph(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    range: SankeyRange,
): FlowGraph {
    val graph = FlowGraph()
    val records = budget.monthRecords.associateBy { it.field("month") }
    val months = ActualMonths.rangeInclusive(range.firstMonth, range.lastMonth).mapNotNull(records::get)
    if (months.isEmpty()) return graph
    val toBudget = months.last().minor("toBudget")
    val budgeted = graph.add(flowNode("budgeted", FlowNodeKind.BUDGETED, FlowLayer.BUDGET, "", null))
    val available = graph.add(flowNode("available", FlowNodeKind.AVAILABLE_FUNDS, FlowLayer.ACCOUNT, "", null))
    val received = receipts(budget, range)
    budgetLines(meta, months, budget.release).forEach { line ->
        val category = line.category
        val value = if (category.income) line.received else line.budgeted
        when {
            category.income -> {
                graph.link(graph.add(incomeCategoryNode(category)), available, value, received[category.id].orEmpty())
            }

            value >= 0L -> {
                val group = graph.add(groupNode(category))
                graph.link(group, graph.add(categoryNode(category)), value)
                graph.link(budgeted, group, value)
                graph.link(available, budgeted, value)
            }

            else -> {
                val from =
                    FlowNode(
                        "from:${category.id}",
                        FlowNodeKind.FROM_CATEGORY,
                        FlowLayer.ACCOUNT,
                        category.name,
                        category.id,
                        true,
                        null,
                        emptyList(),
                    )
                graph.link(graph.add(from), budgeted, -value)
                graph.link(available, budgeted, value)
            }
        }
    }
    if (toBudget > 0L) {
        graph.link(available, graph.add(flowNode("to_budget", FlowNodeKind.TO_BUDGET, FlowLayer.CATEGORY_GROUP, "", null)), toBudget)
    } else {
        val over = FlowNode("to_budget", FlowNodeKind.OVERBUDGETED, FlowLayer.ACCOUNT, "", null, true, null, emptyList())
        graph.link(graph.add(over), budgeted, -toBudget)
        graph.link(available, budgeted, toBudget)
    }
    val previous = ActualMonths.add(range.firstMonth, -1)
    graph.link(
        graph.add(flowNode("from_previous_month", FlowNodeKind.FROM_MONTH, FlowLayer.INCOME_CATEGORY, previous, null)),
        available,
        months.first().minor("fromLastMonth"),
    )
    val nextMonth = ActualMonths.add(range.lastMonth, 1)
    val forNext = (records[nextMonth]?.minor("fromLastMonth") ?: 0L) - toBudget
    graph.link(available, graph.add(flowNode("for_next_month", FlowNodeKind.FOR_MONTH, FlowLayer.BUDGET, nextMonth, null)), forNext)
    val overspent = abs(months.sumOf { it.minor("lastMonthOverspent") })
    graph.link(available, graph.add(flowNode("last_month_overspent", FlowNodeKind.OVERSPENT, FlowLayer.BUDGET, "", null)), overspent)
    return graph
}

/** Each category's budgeted and received amounts added up over [months], keeping those the card's category filters match. */
private fun budgetLines(
    meta: SankeyCardMeta,
    months: List<JsonObject>,
    release: ActualRelease,
): List<BudgetLine> {
    val lines = LinkedHashMap<String, BudgetLine>()
    months.flatMap(::monthGroups).forEach { group ->
        val groupId = group.field("id").orEmpty()
        group.categories().forEach { json ->
            val id = json.field("id").orEmpty()
            val line =
                lines.getOrPut(id) {
                    val category =
                        FlowCategory(
                            id,
                            json.field("name").orEmpty(),
                            groupId,
                            group.field("name").orEmpty(),
                            group.flag("is_income") == true,
                        )
                    BudgetLine(category, 0L, 0L)
                }
            line.budgeted += json.minor("budgeted")
            line.received += json.minor("received")
        }
    }
    val filters = JsonArray(meta.conditions.filter { (it as? JsonObject)?.field("field") in setOf("category", "category_group") })
    val match = ReportConditions.matcher(filters, meta.conditionsOp, release)
    return lines.values.filter { line ->
        val category = line.category
        val amount = if (category.income) line.received else line.budgeted
        amount != 0L &&
            match(
                ReportTransaction(
                    account = null,
                    amount = 0L,
                    date = "",
                    payee = null,
                    category = category.id,
                    categoryGroup = category.groupId,
                    notes = null,
                    importedPayee = null,
                    cleared = false,
                    reconciled = false,
                    transfer = false,
                    parent = false,
                    accountOffBudget = null,
                    names = mapOf("category" to category.name, "category_group" to category.groupName),
                ),
            )
    }
}

private fun JsonObject.minor(key: String): Long = amount(key)?.toLong() ?: 0L
