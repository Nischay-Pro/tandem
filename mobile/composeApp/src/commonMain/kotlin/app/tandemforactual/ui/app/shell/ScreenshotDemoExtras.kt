package app.tandemforactual.ui.app.shell

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.orders.RetailCharge
import app.tandemforactual.data.orders.RetailItem
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.PayFrequency
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.data.planning.saveCryptoHolding
import app.tandemforactual.data.store.observeAccountBalanceThrough
import app.tandemforactual.ui.core.format.NumberUnits.PERCENT
import app.tandemforactual.ui.core.format.NumberUnits.TENTHS_PER_UNIT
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
        val balance =
            session.repository?.observeAccountBalanceThrough(budgetId, brokerage.id, today)?.first() ?: brokerage.balanceMinor ?: 0L
        demoHoldings(brokerage.id, balance, today).forEach { planning.saveHolding(budgetId, it) }
    }
    if (store.cryptoHoldings().first().isEmpty()) {
        store.saveCryptoHolding(
            CryptoHolding(
                "demo-coin-btc",
                "",
                "BTC",
                "Bitcoin",
                "0.042",
                null,
                manualValueMinor = 395_000L,
                priceUsd = null,
                pricedAtEpochMillis = null,
            ),
        )
        store.saveCryptoHolding(
            CryptoHolding(
                "demo-coin-eth",
                "",
                "ETH",
                "Ether",
                "0.75",
                null,
                manualValueMinor = 262_500L,
                priceUsd = null,
                pricedAtEpochMillis = null,
            ),
        )
    }
    if (planning.paySchedule == null) {
        planning.savePaySchedule(
            budgetId,
            PaySchedule(PayFrequency.BIWEEKLY, ActualDates.addDays(today, DAYS_TO_NEXT_PAYDAY), takeHomeMinor = 165_000L),
        )
    }
    if (session.retailOrderList(budgetId).first().isEmpty()) {
        val items = listOf(RetailItem("USB-C charging cable", 1_299L), RetailItem("Notebook, 3 pack", 1_100L))
        val charges = listOf(RetailCharge("om-1", today, -2_399L, items))
        val order = RetailOrder("114-2026-0001", "Online Marketplace", today, charges, null, false, emptySet())
        session.importRetailOrders(budgetId, listOf(order), today)
    }
}

/** Two funds splitting [balanceMinor] about 75/25, priced so their market value adds up to the balance to the cent. */
private fun demoHoldings(
    accountId: String,
    balanceMinor: Long,
    today: String,
): List<Holding> {
    val stockTenths = balanceMinor * STOCK_SHARE_PARTS / SHARE_PARTS / (STOCK_PRICE / TENTHS_PER_UNIT)
    val stockValue = stockTenths * (STOCK_PRICE / TENTHS_PER_UNIT)
    val bondValue = balanceMinor - stockValue
    val bondUnits = (bondValue * UNIT_SCALE + BOND_PRICE / 2) / BOND_PRICE
    return listOf(
        Holding(
            "demo-holding-total",
            accountId,
            "Total market index fund",
            "${stockTenths / TENTHS_PER_UNIT}.${stockTenths % TENTHS_PER_UNIT}",
            stockValue * STOCK_COST_BASIS_PERCENT / PERCENT,
            STOCK_PRICE,
            pricedOn = today,
        ),
        Holding(
            "demo-holding-bonds",
            accountId,
            "Bond index fund",
            "${bondUnits / UNIT_SCALE}.${(bondUnits % UNIT_SCALE).toString().padStart(UNIT_DECIMALS, '0')}",
            bondValue * BOND_COST_BASIS_PERCENT / PERCENT,
            BOND_PRICE,
            pricedOn = today,
        ),
    )
}

private const val STOCK_PRICE = 26_120L
private const val BOND_PRICE = 7_315L
private const val UNIT_SCALE = 10_000L
private const val UNIT_DECIMALS = 4
private const val STOCK_SHARE_PARTS = 3
private const val SHARE_PARTS = 4
private const val STOCK_COST_BASIS_PERCENT = 92
private const val BOND_COST_BASIS_PERCENT = 98
private const val DAYS_TO_NEXT_PAYDAY = 3
