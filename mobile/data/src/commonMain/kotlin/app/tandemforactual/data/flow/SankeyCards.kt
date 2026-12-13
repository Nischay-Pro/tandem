package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportConditions
import app.tandemforactual.data.formula.ReportTimeFrame
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.UnsupportedFormulaException
import app.tandemforactual.data.formula.amount
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What a Sankey card shows: money as spent from accounts, or as budgeted into categories. */
enum class SankeyMode {
    SPENT,
    BUDGETED,
}

/** A Sankey card worked out: its flow, or null when it uses a filter Tandem can't apply, and the months it covers. */
data class SankeyCard(
    val meta: SankeyCardMeta,
    val flow: MoneyFlow?,
    val startMonth: String,
    val endMonth: String,
    val fromDate: String,
    val throughDate: String,
)

/** A Sankey card over this budget, at most [maxNodes] nodes to a column, as Actual's Sankey card groups and orders it. */
fun sankeyCard(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    maxNodes: Int,
): SankeyCard {
    val frames = ReportTimeFrame(budget.today)
    val (start, end) = frames.range(meta.timeFrame)
    val (first, last) = frames.days(meta.timeFrame)
    val graph =
        try {
            if (meta.mode == SankeyMode.SPENT) spentGraph(meta, budget, first, last) else budgetedGraph(meta, budget, start, end)
        } catch (_: UnsupportedFormulaException) {
            null
        }
    val flow =
        graph?.run {
            clean()
            groupOther(minOf(meta.topN, maxNodes), perGroup = meta.sort != FlowSort.GLOBAL)
            sort(meta.sort, budgetOrder(budget))
            keepLayers(meta.layerFrom, meta.layerTo)
            toFlow()
        }
    return SankeyCard(meta, flow, start.take(CivilCalendar.MONTH_TEXT_LENGTH), end.take(CivilCalendar.MONTH_TEXT_LENGTH), first, last)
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

/** Spent view: payee to income category to account, then account to group to category, like Actual's transaction graph. */
private fun spentGraph(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    first: String,
    last: String,
): FlowGraph {
    val categories = flowCategories(budget)
    val match = ReportConditions.matcher(meta.conditions, meta.conditionsOp)
    val sums = LinkedHashMap<Triple<FlowCategory, FlowNode, ReportTransaction>, Long>()
    val keys = LinkedHashMap<Triple<String, String, String?>, Triple<FlowCategory, FlowNode, ReportTransaction>>()
    budget.transactions.filter { it.date >= first && it.date <= last && match(it) }.forEach { transaction ->
        val category = transaction.category?.let(categories::get) ?: return@forEach
        val account = accountNode(transaction, meta.groupAccounts) ?: return@forEach
        val key = keys.getOrPut(Triple(category.id, account.id, transaction.payee)) { Triple(category, account, transaction) }
        sums[key] = (sums[key] ?: 0L) + transaction.amount
    }
    val graph = FlowGraph()
    sums.forEach { (key, amount) -> addSpentEntry(graph, key.first, graph.add(key.second), key.third, amount) }
    return graph
}

private fun accountNode(
    transaction: ReportTransaction,
    grouped: Boolean,
): FlowNode? {
    val id = transaction.account ?: return null
    val name = transaction.names["account"] ?: return null
    if (grouped) return flowNode("all_accounts", FlowNodeKind.ALL_ACCOUNTS, FlowLayer.ACCOUNT, "", null)
    return flowNode("account:$id", FlowNodeKind.ACCOUNT, FlowLayer.ACCOUNT, name, id).copy(colorKey = "account:$id")
}

private fun addSpentEntry(
    graph: FlowGraph,
    category: FlowCategory,
    account: String,
    transaction: ReportTransaction,
    amount: Long,
) {
    val value = abs(amount)
    when {
        category.income && amount < 0L -> {
            val name = transaction.names["payee"] ?: category.name
            val reversed =
                FlowNode(
                    "${category.id}__negative",
                    FlowNodeKind.CATEGORY,
                    FlowLayer.CATEGORY_GROUP,
                    name,
                    category.id,
                    true,
                    null,
                    emptyList(),
                )
            graph.link(account, graph.add(reversed), value)
        }

        category.income -> {
            val node = graph.add(incomeCategoryNode(category))
            graph.link(node, account, value)
            if (transaction.payee != null) graph.link(graph.add(payeeNode(transaction, "${category.id}__no_payee")), node, value)
        }

        amount < 0L -> {
            val group = graph.add(groupNode(category))
            graph.link(account, group, value)
            graph.link(group, graph.add(categoryNode(category)), value)
        }

        else -> {
            val refund =
                graph.add(
                    flowNode("${category.id}__negative", FlowNodeKind.CATEGORY, FlowLayer.INCOME_CATEGORY, category.name, category.id),
                )
            graph.link(refund, account, value)
            graph.link(graph.add(payeeNode(transaction, "${category.id}__no_payee")), refund, value)
        }
    }
}

private class BudgetLine(
    val category: FlowCategory,
    var budgeted: Long,
    var received: Long,
)

/** Budgeted view: income categories into the funds available, then into what was budgeted, like Actual's budget graph. */
private fun budgetedGraph(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    start: String,
    end: String,
): FlowGraph {
    val graph = FlowGraph()
    val records = budget.monthRecords.associateBy { it.field("month") }
    val months = ActualMonths.rangeInclusive(start.take(7), end.take(7)).mapNotNull(records::get)
    if (months.isEmpty()) return graph
    val toBudget = months.last().minor("toBudget")
    val budgeted = graph.add(flowNode("budgeted", FlowNodeKind.BUDGETED, FlowLayer.BUDGET, "", null))
    val available = graph.add(flowNode("available", FlowNodeKind.AVAILABLE_FUNDS, FlowLayer.ACCOUNT, "", null))
    budgetLines(meta, months).forEach { line ->
        val category = line.category
        val value = if (category.income) line.received else line.budgeted
        when {
            category.income -> {
                graph.link(graph.add(incomeCategoryNode(category)), available, value)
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
    val previous = ActualMonths.add(start.take(7), -1)
    graph.link(
        graph.add(flowNode("from_previous_month", FlowNodeKind.FROM_MONTH, FlowLayer.INCOME_CATEGORY, previous, null)),
        available,
        months.first().minor("fromLastMonth"),
    )
    val nextMonth = ActualMonths.add(end.take(7), 1)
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
    val match = ReportConditions.matcher(filters, meta.conditionsOp)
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
