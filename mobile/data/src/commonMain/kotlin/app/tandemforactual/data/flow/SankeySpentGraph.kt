package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportConditions
import app.tandemforactual.data.formula.ReportTransaction
import kotlin.math.abs

/** One row of Actual's spent query: a category's total in one account, from one payee where the release splits by payee. */
private class SpentRow(
    val category: FlowCategory,
    val sample: ReportTransaction,
    val payee: String?,
    var amount: Long,
)

/** Spent view: payee to income category to account, then account to group to category, like Actual's transaction graph. */
internal fun spentGraph(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    range: SankeyRange,
    release: ActualRelease,
): FlowGraph {
    val categories = flowCategories(budget)
    val byPayee = release.sankeyPayeePaths
    val netted = meta.groupAccounts && byPayee
    val rows = LinkedHashMap<Triple<String, String?, String?>, SpentRow>()
    inRange(meta, budget, range).forEach { transaction ->
        val category = transaction.category?.let(categories::get) ?: return@forEach
        val account = transaction.account?.takeIf { transaction.names["account"] != null } ?: return@forEach
        val payee = transaction.payee?.takeIf { transaction.names["payee"] != null }?.takeIf { byPayee || category.income }
        val key = Triple(category.id, account.takeUnless { netted }, payee)
        rows.getOrPut(key) { SpentRow(category, transaction, payee, 0L) }.amount += transaction.amount
    }
    val graph = FlowGraph()
    rows.values.forEach { row ->
        val account = graph.add(accountNode(row.sample, meta.groupAccounts))
        addSpentEntry(graph, row, account, byPayee)
    }
    return graph
}

private fun inRange(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    range: SankeyRange,
): List<ReportTransaction> {
    val match = ReportConditions.matcher(meta.conditions, meta.conditionsOp)
    return budget.transactions.filter { it.date >= range.firstDay && it.date <= range.lastDay && match(it) }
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

private fun addSpentEntry(
    graph: FlowGraph,
    row: SpentRow,
    account: String,
    byPayee: Boolean,
) {
    val category = row.category
    val value = abs(row.amount)
    val payee = row.sample.takeIf { row.payee != null }
    when {
        category.income && row.amount < 0L -> {
            val name = payee?.names?.get("payee") ?: category.name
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
            if (payee != null) graph.link(graph.add(payeeNode(payee, "${category.id}__no_payee")), node, value)
        }

        row.amount < 0L -> {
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
            if (byPayee) graph.link(graph.add(payeeNode(payee, "${category.id}__no_payee")), refund, value)
        }
    }
}

/**
 * Whether Actual would draw transfers between accounts on this card: transfers in on-budget accounts whose both sides
 * match, netted between each pair of accounts on Actual 26.11, and with round trips through several accounts cancelled
 * from Actual 26.12, which leaves bands exactly when some account sends more than it receives.
 */
internal fun transfersShown(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
    range: SankeyRange,
    release: ActualRelease,
): Boolean {
    if (meta.mode != SankeyMode.SPENT || !meta.showTransfers || meta.groupAccounts) return false
    if (meta.layerFrom > FlowLayer.ACCOUNT || meta.layerTo < FlowLayer.ACCOUNT) return false
    val legs = inRange(meta, budget, range).filter { it.transferId != null && it.accountOffBudget != true && it.names["account"] != null }
    val byId = legs.filter { it.id != null }.associateBy { it.id }
    val totals = TransferTotals(perAccount = release.sankeyPayeePaths)
    legs.forEach { from ->
        val to = byId[from.transferId] ?: return@forEach
        val (fromAccount, toAccount) = from.account.orEmpty() to to.account.orEmpty()
        if (fromAccount <= toAccount) totals.add(fromAccount, toAccount, from.amount)
    }
    return totals.unbalanced
}

/** Transfer totals by account, where round trips cancel out, or by pair of accounts, where only a pair's own transfers do. */
private class TransferTotals(
    private val perAccount: Boolean,
) {
    private val totals = LinkedHashMap<String, Long>()

    val unbalanced get() = totals.values.any { it != 0L }

    fun add(
        fromAccount: String,
        toAccount: String,
        amount: Long,
    ) {
        val source = if (amount < 0L) fromAccount else toAccount
        val target = if (source == fromAccount) toAccount else fromAccount
        val moved = abs(amount)
        when {
            !perAccount -> {
                put("$fromAccount|$toAccount", if (source == fromAccount) moved else -moved)
            }

            source != target && moved != 0L -> {
                put(source, -moved)
                put(target, moved)
            }
        }
    }

    private fun put(
        key: String,
        change: Long,
    ) {
        totals[key] = (totals[key] ?: 0L) + change
    }
}
