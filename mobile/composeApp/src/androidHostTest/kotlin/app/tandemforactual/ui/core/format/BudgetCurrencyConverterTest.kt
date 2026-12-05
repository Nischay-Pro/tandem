package app.tandemforactual.ui.core.format

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.ui.core.state.LiveAccountSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class BudgetCurrencyConverterTest {
    private val converter =
        BudgetCurrencyConverter(
            mapOf("euro" to "EUR", "yen" to "JPY", "won" to "KRW", "dollars" to "USD"),
            "USD",
            listOf(ExchangeRate("JPY", "USD", "0.0067", "2026-11-01")),
        )

    private fun account(
        id: String,
        balance: Long?,
    ) = LiveAccountSummary(id, id, balance, AccountKind.BANK, offBudget = false)

    @Test
    fun balancesComeInTheBudgetsCurrencyAndAccountsWithoutARateAreLeftOut() {
        val accounts = listOf(account("dollars", 200_000), account("yen", 30_000_000), account("euro", 5_000), account("cash", null))

        assertEquals(
            listOf(account("dollars", 200_000), account("yen", 201_000), account("cash", null)),
            converter.inBudgetCurrency(accounts),
        )
    }

    @Test
    fun missingRatesNameEachCurrencyOnceInOrder() {
        val accounts = listOf(account("won", 1), account("euro", 1), account("euro", 2), account("yen", 3), account("dollars", 4))

        assertEquals(listOf("EUR", "KRW"), converter.missingRates(accounts))
    }

    @Test
    fun transactionsComeInTheBudgetsCurrencyAtTheirDate() {
        fun tx(
            account: String?,
            amount: Long?,
            date: String = "2026-11-02",
        ) = SearchableBudgetTransaction("id", date, account, null, null, amount, null, null, null, null, null, false, false)

        val transactions =
            listOf(
                tx("dollars", -500),
                tx("yen", -30_000),
                tx("yen", -30_000, "2026-10-01"),
                tx("euro", -10),
                tx(null, -1),
                tx("yen", null),
            )

        assertEquals(
            listOf(tx("dollars", -500), tx("yen", -201), tx("yen", -201, "2026-10-01"), tx(null, -1), tx("yen", null)),
            converter.transactionsInBudgetCurrency(transactions),
        )
        val local = BudgetCurrencyConverter(mapOf("dollars" to "USD"), "USD", emptyList())
        assertEquals(transactions, local.transactionsInBudgetCurrency(transactions))
    }
}
