package app.tandemforactual.ui.core.format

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
}
