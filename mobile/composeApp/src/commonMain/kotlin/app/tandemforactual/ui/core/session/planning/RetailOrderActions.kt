package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.orders.OrderColumnMapping
import app.tandemforactual.data.orders.OrderImportResult
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.orders.RetailOrders
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.recoverExpected
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How far back an import keeps orders: older ones are past matching to new transactions. */
internal const val RETAIL_ORDER_DAYS_KEPT = 730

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

internal suspend fun <T> orderAction(
    failed: T,
    action: suspend () -> T,
): T = recoverExpected({ withContext(Dispatchers.Default) { action() } }) { failed }
