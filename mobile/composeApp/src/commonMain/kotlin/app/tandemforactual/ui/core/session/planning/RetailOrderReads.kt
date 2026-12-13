package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.orders.ORDER_DAYS_BEFORE
import app.tandemforactual.data.orders.OrderColumnMapping
import app.tandemforactual.data.orders.OrderTransaction
import app.tandemforactual.data.orders.REFUND_DAYS_AFTER
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.orders.RetailOrders
import app.tandemforactual.data.orders.orderTransactions
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.PAYEE_RECORD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.session.SessionHost
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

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
                TRANSACTION_RECORD,
                fromDate = ActualDates.addDays(first, -ORDER_DAYS_BEFORE),
                throughDate = ActualDates.addDays(dates.max(), REFUND_DAYS_AFTER),
            )
        orderTransactions(records, repository.findRecords(budgetId, PAYEE_RECORD), repository.findRecords(budgetId, ACCOUNT_RECORD))
    }
}
