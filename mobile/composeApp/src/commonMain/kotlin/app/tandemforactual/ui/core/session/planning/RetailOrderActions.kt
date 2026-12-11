package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.orders.ORDER_DAYS_BEFORE
import app.tandemforactual.data.orders.OrderColumnMapping
import app.tandemforactual.data.orders.OrderImportResult
import app.tandemforactual.data.orders.OrderTransaction
import app.tandemforactual.data.orders.REFUND_DAYS_AFTER
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.orders.RetailOrders
import app.tandemforactual.data.orders.orderTransactions
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.ui.core.session.SessionHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/** How far back an import keeps orders: older ones are past matching to new transactions. */
internal const val RETAIL_ORDER_DAYS_KEPT = 730

internal fun SessionHost.retailOrders(budgetId: String): RetailOrders? =
    budgetId.takeIf(String::isNotBlank)?.let(planning::planningStore)?.let(::RetailOrders)

/** The budget's imported orders, or none without storage. */
internal fun SessionHost.retailOrderList(budgetId: String): Flow<List<RetailOrder>> =
    retailOrders(budgetId)?.orders() ?: flowOf(emptyList())

/** The column mapping saved for each retailer whose export needed one. */
internal fun SessionHost.retailOrderMappings(budgetId: String): Flow<List<OrderColumnMapping>> =
    retailOrders(budgetId)?.mappings() ?: flowOf(emptyList())

/** The category each item was given before, by retailer key and item key. */
internal fun SessionHost.retailItemCategories(budgetId: String): Flow<Map<String, Map<String, String>>> =
    retailOrders(budgetId)?.itemCategories() ?: flowOf(emptyMap())

/** Keeps [orders] from the last two years, merged into those already imported. Null when nothing could be saved. */
internal suspend fun SessionHost.importRetailOrders(
    budgetId: String,
    orders: List<RetailOrder>,
    today: String,
): OrderImportResult? {
    if (refuseWriteInReadOnlyMode()) return null
    return orderAction(null) { retailOrders(budgetId)?.import(orders, ActualDates.addDays(today, -RETAIL_ORDER_DAYS_KEPT)) }
}

/** Saves how to read a retailer's export for next time. */
internal suspend fun SessionHost.saveRetailOrderMapping(
    budgetId: String,
    mapping: OrderColumnMapping,
): Boolean = changeRetailOrders(budgetId) { save(mapping) }

/** Sets a charge aside, or brings it back to wait for a match. */
internal suspend fun SessionHost.setRetailChargeDismissed(
    budgetId: String,
    order: RetailOrder,
    key: String,
    dismissed: Boolean,
): Boolean = changeRetailOrders(budgetId) { setDismissed(order, key, dismissed) }

/** Removes imported orders, such as those whose charges are all matched or set aside. */
internal suspend fun SessionHost.removeRetailOrders(
    budgetId: String,
    orders: List<RetailOrder>,
): Boolean = changeRetailOrders(budgetId) { delete(orders) }

/** Remembers the categories confirmed for a retailer's items, for its next orders. */
internal suspend fun SessionHost.learnRetailItemCategories(
    budgetId: String,
    retailer: String,
    categories: Map<String, String>,
): Boolean = changeRetailOrders(budgetId) { learn(retailer, categories) }

/** The transactions in reach of [orders]' charges, from the days before the first to the refund window after the last. */
internal suspend fun SessionHost.retailOrderTransactions(
    budgetId: String,
    orders: List<RetailOrder>,
): List<OrderTransaction> {
    val repository = repository ?: return emptyList()
    val dates = orders.flatMap { order -> order.charges.map { it.date } }
    val first = dates.minOrNull() ?: return emptyList()
    return orderAction(emptyList()) {
        val records =
            repository.findRecords(
                budgetId,
                "transaction",
                fromDate = ActualDates.addDays(first, -ORDER_DAYS_BEFORE),
                throughDate = ActualDates.addDays(dates.max(), REFUND_DAYS_AFTER),
            )
        orderTransactions(records, repository.findRecords(budgetId, "payee"), repository.findRecords(budgetId, "account"))
    }
}

/** Runs [change] on the budget's orders unless it is read-only. Returns whether it ran. */
private suspend fun SessionHost.changeRetailOrders(
    budgetId: String,
    change: suspend RetailOrders.() -> Unit,
): Boolean {
    if (refuseWriteInReadOnlyMode()) return false
    val orders = retailOrders(budgetId) ?: return false
    return orderAction(false) {
        orders.change()
        true
    }
}

private suspend fun <T> orderAction(
    failed: T,
    action: suspend () -> T,
): T =
    try {
        withContext(Dispatchers.Default) { action() }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        failed
    }
