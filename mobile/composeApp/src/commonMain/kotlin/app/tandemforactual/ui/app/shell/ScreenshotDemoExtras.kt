package app.tandemforactual.ui.app.shell

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.orders.RetailCharge
import app.tandemforactual.data.orders.RetailItem
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.PayFrequency
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.data.planning.saveCryptoHolding
import app.tandemforactual.ui.core.session.planning.importRetailOrders
import app.tandemforactual.ui.core.session.planning.retailOrderList
import kotlinx.coroutines.flow.first

/** Holdings, coins, paydays and an order for the demo budget, so those screens show content in screenshots. */
internal suspend fun seedDemoHoldingsAndOrders(
    ctx: ShellContext,
    budgetId: String,
) {
    val session = ctx.mobileSession
    val planning = session.planning
    val store = planning.writableStore(budgetId) ?: return
    val today = session.currentDateIso()
    val brokerage = ctx.shell.liveAccounts.firstOrNull { it.name.contains("brokerage", ignoreCase = true) }
    if (planning.holdings.isEmpty() && brokerage != null) {
        listOf(
            Holding("demo-holding-total", brokerage.id, "Total market index fund", "62.5", 1_480_000L, 26_120L, pricedOn = today),
            Holding("demo-holding-bonds", brokerage.id, "Bond index fund", "75", 540_000L, 7_315L, pricedOn = today),
        ).forEach { planning.saveHolding(budgetId, it) }
    }
    if (store.cryptoHoldings().first().isEmpty()) {
        store.saveCryptoHolding(CryptoHolding("demo-coin-btc", "", "BTC", "Bitcoin", "0.042", null, 395_000L, null, null))
        store.saveCryptoHolding(CryptoHolding("demo-coin-eth", "", "ETH", "Ether", "0.75", null, 262_500L, null, null))
    }
    if (planning.paySchedule == null) {
        planning.savePaySchedule(budgetId, PaySchedule(PayFrequency.BIWEEKLY, ActualDates.addDays(today, 3), 165_000L))
    }
    if (session.retailOrderList(budgetId).first().isEmpty()) {
        val items = listOf(RetailItem("USB-C charging cable", 1_299L), RetailItem("Notebook, 3 pack", 1_100L))
        val charges = listOf(RetailCharge("om-1", today, -2_399L, items))
        val order = RetailOrder("114-2026-0001", "Online Marketplace", today, charges, null, false, emptySet())
        session.importRetailOrders(budgetId, listOf(order), today)
    }
}

/** Shows one demo transaction as waiting to sync, in memory only, for the Pending changes screenshot. */
internal fun showDemoPendingChange(
    ctx: ShellContext,
    budgetId: String,
    payee: String?,
) {
    val transaction = ctx.shell.liveActivityTransactions.firstOrNull { it.payee == payee } ?: return
    val recordId = transaction.recordId ?: return
    val now = ctx.mobileSession.nowEpochMillis()
    ctx.mobileSession.replacePendingWrites(
        listOf(
            OutboxOperationEntity(
                operationId = "demo-pending",
                idempotencyKey = "demo-pending",
                budgetId = budgetId,
                recordType = "transaction",
                recordId = recordId,
                action = "update",
                baseRevision = null,
                baseSnapshotJson = null,
                patchJson = "{}",
                optimisticJson = null,
                optimisticRecordDate = null,
                optimisticAccountId = transaction.accountId,
                optimisticCategoryId = null,
                optimisticPayeeId = null,
                optimisticAmountMinor = transaction.amountMinorUnits,
                optimisticBudgetMonth = null,
                status = "queued",
                attemptCount = 0,
                serverOperationId = null,
                lastErrorCode = null,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            ),
        ),
    )
}
