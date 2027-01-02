package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportConditions
import app.tandemforactual.data.formula.ReportTransaction
import kotlin.math.abs

/**
 * One row of Actual's spent query: a category's total in one account, from one payee where the query groups by payee.
 * [first] is the row SQLite takes the payee name and the row's place in the results from: its earliest transaction, and
 * on the same day the one made first, which Actual's creation-time sort order stands in for. [entries] are the
 * transactions it adds up.
 */
private class SpentRow(
    val category: FlowCategory,
    var first: ReportTransaction,
    val payee: String?,
    var amount: Long,
) {
    val entries = mutableListOf<FlowEntry>()
}

/**
 * Spent view: payee to income category to account, then account to group to category, like Actual's transaction graph,
 * with Actual's transfer bands between accounts. Also says whether transfers Actual can't draw were left out.
 */
internal fun spentGraph(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    range: SankeyRange,
    release: ActualRelease,
): Pair<FlowGraph, Boolean> {
    val transactions = inRange(meta, budget, range)
    val graph = FlowGraph()
    spentRows(meta, budget, transactions, release).forEach { row ->
        addSpentEntry(graph, row, accountNode(row.first, meta.groupAccounts), release)
    }
    val transfers = sankeyTransfers(meta, transactions, release)
    transfers.bands.forEach { band ->
        val from = graph.add(accountNode(band.from, grouped = false))
        val to = graph.add(accountNode(band.to, grouped = false))
        graph.link(from, to, band.amount, band.sent, band.received)
    }
    return graph to transfers.leftOut
}

private fun inRange(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    range: SankeyRange,
): List<ReportTransaction> {
    val match = ReportConditions.matcher(meta.conditions, meta.conditionsOp, budget.release)
    return budget.transactions.filter { it.date >= range.firstDay && it.date <= range.lastDay && match(it) }
}

/**
 * Actual's spent query rows, category by category in budget order and in the query's order within each: by category,
 * account and payee from Actual 26.12, netted across accounts by category and payee when accounts are grouped, and by
 * category and account on Actual 26.11, where only income is also split by payee.
 */
private fun spentRows(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    transactions: List<ReportTransaction>,
    release: ActualRelease,
): List<SpentRow> {
    val categories = flowCategories(budget)
    val byPayee = release.sankeyPayeePaths
    val rows = LinkedHashMap<Triple<String, String, String?>, SpentRow>()
    // From 27.1 the card counts on-budget accounts only.
    val counted = if (release.sankeyGroupsByShare) transactions.filter { it.accountOffBudget != true } else transactions
    counted.forEach { transaction ->
        val category = transaction.category?.let(categories::get) ?: return@forEach
        val account = transaction.account?.takeIf { !transaction.names["account"].isNullOrEmpty() } ?: return@forEach
        val payee = transaction.payee?.takeIf { transaction.names["payee"] != null }?.takeIf { byPayee || category.income }
        val row = rows.getOrPut(Triple(category.id, account, payee)) { SpentRow(category, transaction, payee, 0L) }
        row.amount += transaction.amount
        row.entries += FlowEntry(transaction.id, transaction.amount)
        if (compareValuesBy(transaction, row.first, { it.date }, { it.sortOrder }) < 0) row.first = transaction
    }
    val order = (budgetOrder(budget).map { it.removePrefix(CATEGORY_PREFIX) } + categories.keys).distinct()
    val rank = order.withIndex().associate { it.value to it.index }
    val sorted = rows.values.sortedWith(compareBy<SpentRow> { rank[it.category.id] }.then(QUERY_ORDER))
    return if (meta.groupAccounts && byPayee) netAcrossAccounts(sorted) else sorted
}

/** Actual's `ORDER BY date DESC, starting_balance_flag, sort_order DESC, id`, read from each row's first transaction. */
private val QUERY_ORDER =
    compareByDescending<SpentRow> { it.first.date }
        .thenBy { it.first.startingBalance }
        .thenByDescending { it.first.sortOrder }
        .thenBy { it.first.id.orEmpty() }

/** Actual 26.12's `aggregateCategoryData`: each category and payee netted across accounts, in first-seen order, zeros dropped. */
private fun netAcrossAccounts(rows: List<SpentRow>): List<SpentRow> {
    val netted = LinkedHashMap<Pair<String, String?>, SpentRow>()
    rows.forEach { row ->
        val sum = netted.getOrPut(row.category.id to row.payee) { SpentRow(row.category, row.first, row.payee, 0L) }
        sum.amount += row.amount
        sum.entries += row.entries
    }
    return netted.values.filter { it.amount != 0L }
}

private fun accountNode(
    transaction: ReportTransaction,
    grouped: Boolean,
): FlowNode {
    if (grouped) return flowNode("all_accounts", FlowNodeKind.ALL_ACCOUNTS, FlowLayer.ACCOUNT, "", null)
    val id = transaction.account
    return flowNode("account:$id", FlowNodeKind.ACCOUNT, FlowLayer.ACCOUNT, transaction.names["account"].orEmpty(), id)
        .copy(colorKey = "account:$id")
}

/**
 * One row into the graph as Actual's `createTransactionsGraph` adds it. A node keeps the label of the row that made it,
 * which for a reversed income and an Actual 26.11 refund is that row's payee, or its category when it has none.
 */
private fun addSpentEntry(
    graph: FlowGraph,
    row: SpentRow,
    accountNode: FlowNode,
    release: ActualRelease,
) {
    val byPayee = release.sankeyPayeePaths
    // From 27.1 an income category is added before its account, the order the height limit goes by.
    if (!release.sankeyGroupsByShare) graph.add(accountNode)
    val account = accountNode.id
    val category = row.category
    val value = abs(row.amount)
    val label = row.first.names["payee"]?.takeIf { it.isNotEmpty() } ?: category.name
    val payee = row.first.takeIf { row.payee != null }
    when {
        category.income && row.amount < 0L -> {
            val reversed =
                FlowNode(category.negativeId, FlowNodeKind.CATEGORY, FlowLayer.CATEGORY_GROUP, label, category.id, true, null, emptyList())
            graph.add(accountNode)
            val id = graph.add(reversed)
            // From 27.1, rows that would name it differently leave it with the category's name.
            if (release.sankeyGroupsByShare) graph.rename(id, label, category.name)
            graph.link(account, id, value, row.entries)
        }

        category.income -> {
            val node = graph.add(incomeCategoryNode(category))
            graph.add(accountNode)
            graph.link(node, account, value, row.entries)
            // From 27.1, income without a payee comes from "(No payee)".
            if (payee != null || release.sankeyGroupsByShare) {
                graph.link(graph.add(payeeNode(payee, category.noPayeeId)), node, value, row.entries)
            }
        }

        row.amount < 0L -> {
            graph.add(accountNode)
            val group = graph.add(groupNode(category))
            graph.link(account, group, value, row.entries)
            graph.link(group, graph.add(categoryNode(category)), value, row.entries)
        }

        else -> {
            val name = if (byPayee) category.name else label
            val refund = graph.add(flowNode(category.negativeId, FlowNodeKind.CATEGORY, FlowLayer.INCOME_CATEGORY, name, category.id))
            graph.add(accountNode)
            graph.link(refund, account, value, row.entries)
            if (byPayee) graph.link(graph.add(payeeNode(payee, category.noPayeeId)), refund, value, row.entries)
        }
    }
}

private val FlowCategory.negativeId get() = "${id}__negative"

private val FlowCategory.noPayeeId get() = "${id}__no_payee"

private const val CATEGORY_PREFIX = "category:"
