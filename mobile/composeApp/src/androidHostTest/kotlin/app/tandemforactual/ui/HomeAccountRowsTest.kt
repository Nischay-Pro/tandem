package app.tandemforactual.ui

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountedAccount
import app.tandemforactual.data.counting.CountedTransaction
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.feature.home.homeAccountRows
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeAccountRowsTest {
    private val accounts =
        (1..3).map { LiveAccountSummary("a$it", "Account $it", it * 100L, AccountKind.BANK, offBudget = false) } +
            LiveAccountSummary("loan", "Loan", -5_000, AccountKind.LOAN, offBudget = true)

    private val book =
        CountingBook(
            listOf(
                CountedAccount("a1", offBudget = false, closed = false, AccountClass.EVERYDAY, null),
                CountedAccount("a2", offBudget = false, closed = false, AccountClass.EVERYDAY, "EUR"),
                CountedAccount("a3", offBudget = false, closed = false, AccountClass.EVERYDAY, null),
                CountedAccount("old", offBudget = false, closed = true, AccountClass.EVERYDAY, null),
                CountedAccount("loan", offBudget = true, closed = false, AccountClass.DEBT, null),
            ).associateBy { it.id },
            emptyMap(),
            listOf(
                row("a1", 100),
                row("a2", 200),
                row("a3", 300),
                row("old", 900),
                row("loan", -5_000),
            ),
        )

    private fun row(
        account: String,
        amount: Long,
    ) = CountedTransaction("t$account", account, "2026-12-01", amount, null, null, isParent = false, startingBalance = false)

    private val balances = Counting.balances(book, "2026-12-15", "2026-12-15", CountingCurrency("USD", emptyList()), CountingOptions())

    @Test
    fun listsOnBudgetAccountsWithTheModulesOnBudgetTotal() {
        val (shown, total) = homeAccountRows(HomeModule.ACCOUNTS, accounts, balances)
        assertEquals(listOf("a1", "a2", "a3"), shown.map { it.id })
        assertEquals(balances.onBudget, total)
        assertEquals(400, total.totalMinor)
        assertEquals(mapOf("EUR" to 200L), total.unconverted)
    }

    @Test
    fun netWorthIsTheModulesNetWorthAlone() {
        val (shown, total) = homeAccountRows(HomeModule.NET_WORTH, accounts, balances)
        assertEquals(emptyList(), shown)
        assertEquals(balances.netWorth, total)
        assertEquals(-4_600, total.totalMinor)
    }
}
