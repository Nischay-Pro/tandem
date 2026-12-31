package app.tandemforactual.ui.feature.transactions.orders

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.orders.OrderMatch
import app.tandemforactual.data.orders.OrderMatchKind
import app.tandemforactual.data.orders.OrderMatching
import app.tandemforactual.data.orders.OrderTransaction
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.orders.orderApplication
import app.tandemforactual.data.orders.retailerKey
import app.tandemforactual.data.orders.suggestItemCategory
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.suggestedCategoryForPayee
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.orderConfirmingWork
import app.tandemforactual.ui.core.session.planning.learnRetailItemCategories
import app.tandemforactual.ui.core.session.storageSwappedSinceAsked
import app.tandemforactual.ui.core.session.transactions.applyOrderMatches
import app.tandemforactual.ui.core.session.transactions.isSplit
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retail_orders_already_split
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable

/** A match the person is about to confirm: the transaction it goes to and the category for each of its items. */
internal data class OrderPick(
    val match: OrderMatch,
    val transaction: OrderTransaction,
    val categories: List<String?>,
)

internal val OrderMatch.retailer: String get() = charges.first().order.retailer

/** The orders' charges sorted into what can be confirmed, what needs a choice, what has no match, and what is done. */
internal class OrderReview(
    val matching: OrderMatching,
) {
    val ready: List<OrderMatch> = matching.matches.filter { it.kind == OrderMatchKind.CONFIDENT }
    val choose: List<OrderMatch> = matching.matches.filter { it.kind == OrderMatchKind.CHOOSE || it.kind == OrderMatchKind.PARTIAL }
    val unmatched: List<OrderMatch> = matching.matches.filter { it.kind == OrderMatchKind.UNMATCHED }

    /** Orders whose every charge is in a transaction already or set aside. */
    fun finished(orders: List<RetailOrder>): List<RetailOrder> {
        val done = (matching.applied + matching.dismissed).mapTo(mutableSetOf()) { it.charge.key }
        return orders.filter { order -> order.charges.all { it.key in done } }
    }
}

/** The category each of [match]'s items starts with: the one chosen before, a notes rule's, or the payee's usual one. */
internal suspend fun TandemMobileSession.orderPick(
    budgetId: String,
    match: OrderMatch,
    transaction: OrderTransaction,
    learned: Map<String, Map<String, String>>,
    budgetRules: List<BudgetRecordEntity> = ruleRecords,
): OrderPick {
    val retailer = learned[retailerKey(match.retailer)].orEmpty()
    val rules = budgetRules.mapNotNull { it.recordBody() }
    val fallback =
        transaction.payeeId?.let { budgetEdits.suggestedCategoryForPayee(budgetId, it, budgetRules) } ?: transaction.categoryId
    return OrderPick(match, transaction, match.items.map { suggestItemCategory(it.name, retailer, rules, fallback) })
}

/** Writes [picks] into their transactions as one change with one undo; with [learn], remembers their item categories. */
internal suspend fun TandemMobileSession.confirmOrderPicks(
    budgetId: String,
    picks: List<OrderPick>,
    learn: Boolean,
): Boolean {
    val applications = picks.map { orderApplication(it.match, it.transaction, it.categories) }
    if (!transactions.applyOrderMatches(budgetId, applications)) return false
    if (learn) {
        picks.groupBy { it.match.retailer }.forEach { (retailer, group) ->
            val chosen =
                group
                    .flatMap { pick -> pick.match.items.zip(pick.categories) }
                    .mapNotNull { (item, category) -> category?.let { item.name to it } }
                    .toMap()
            learnRetailItemCategories(budgetId, retailer, chosen)
        }
    }
    return true
}

/** Confirms one looked-over match once a Confirm all under way has ended. */
internal suspend fun TandemMobileSession.confirmReviewed(
    budgetId: String,
    pick: OrderPick,
) = finishing(budgetId, failed = { false }) { budget ->
    runningWork.awaitEnd(orderConfirmingWork(budget))
    if (!confirmOrderPicks(budget, listOf(pick), learn = true)) sayNotConfirmed(budget, pick.transaction.id)
}

/** The sheet is closed by now and this page shows no banner, so what was not saved is said in a notice. */
private suspend fun TandemMobileSession.sayNotConfirmed(
    budgetId: String,
    transactionId: String,
) {
    val message =
        when {
            storageSwappedSinceAsked() -> uiText(Res.string.session_budget_data_unavailable)
            transactions.isSplit(budgetId, transactionId) -> uiText(Res.string.retail_orders_already_split)
            else -> transactionWriteMessage
        }
    message?.let { transactions.showNotice(it, budgetId, InlineMessageKind.ERROR) }
}
