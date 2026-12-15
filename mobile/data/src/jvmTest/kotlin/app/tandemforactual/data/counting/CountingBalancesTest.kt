package app.tandemforactual.data.counting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountingBalancesTest {
    private val accounts =
        listOf(
            account("checking"),
            account("closed", closed = true),
            account("brokerage", offBudget = true, accountClass = AccountClass.INVESTMENT),
            account("pension", offBudget = true, accountClass = AccountClass.RETIREMENT),
            account("coins", offBudget = true, accountClass = AccountClass.CRYPTO),
            account("mortgage", offBudget = true, accountClass = AccountClass.DEBT),
        )

    private val rows =
        listOf(
            tx("open", 100_000, account = "checking", date = "2026-01-01", starting = true),
            tx("split", -3_000, account = "checking", date = "2026-06-01", parent = true),
            tx("line1", -1_000, "food", account = "checking", date = "2026-06-01"),
            tx("line2", -2_000, "rent", account = "checking", date = "2026-06-01"),
            tx("old", 5_000, account = "closed", date = "2026-02-01"),
            tx("moved", -5_000, account = "closed", date = "2026-11-30", transfer = "checking"),
            tx("moved-in", 5_000, account = "checking", date = "2026-11-30", transfer = "closed"),
            tx("stock", 40_000, account = "brokerage", date = "2026-03-01"),
            tx("pension", 70_000, account = "pension", date = "2026-03-01"),
            tx("coins", 9_000, account = "coins", date = "2026-03-01"),
            tx("loan", -200_000, account = "mortgage", date = "2026-03-01"),
            tx("future", -999, account = "checking", date = "2026-12-20"),
            tx("no-account", 7, account = null, date = "2026-03-01"),
            tx("deleted-account", 11, account = "gone", date = "2026-03-01"),
        )

    private fun balances(
        through: String,
        options: CountingOptions = CountingOptions(),
        bookAccounts: List<CountedAccount> = accounts,
        currency: CountingCurrency = USD,
    ) = Counting.balances(book(rows, bookAccounts), through, "2026-12-15", currency, options)

    @Test
    fun balancesCountEveryRowUpToTheDayAndSplitsOnce() {
        val result = balances("2026-12-15")
        assertEquals(
            mapOf(
                "checking" to 102_000L,
                "closed" to 0L,
                "brokerage" to 40_000L,
                "pension" to 70_000L,
                "coins" to 9_000L,
                "mortgage" to -200_000L,
            ),
            result.byAccount,
        )
        assertEquals(CountedMoney(102_000, emptyMap(), approximate = false), result.onBudget)
        assertEquals(21_000, result.netWorth.totalMinor)
        assertTrue(result.netWorth.complete)
    }

    @Test
    fun closedAccountsCountForPastDaysOnly() {
        val past = balances("2026-06-30")
        assertEquals(5_000, past.byAccount["closed"])
        assertEquals(102_000, past.onBudget.totalMinor)
        val current = balances("2026-12-31")
        assertEquals(101_001, current.onBudget.totalMinor)
    }

    @Test
    fun aClosedAccountWithMoneyLeftIsStillLeftOutOfTodaysTotals() {
        val result = balances("2026-12-15", bookAccounts = accounts.map { if (it.id == "checking") it.copy(closed = true) else it })
        assertEquals(0, result.onBudget.totalMinor)
        assertEquals(102_000, result.byAccount["checking"])
    }

    @Test
    fun netWorthFollowsTheWhatCountsOptions() {
        assertEquals(-19_000, balances("2026-12-15", CountingOptions(investmentsInNetWorth = false)).netWorth.totalMinor)
        assertEquals(-49_000, balances("2026-12-15", CountingOptions(retirementInNetWorth = false)).netWorth.totalMinor)
        assertEquals(12_000, balances("2026-12-15", CountingOptions(cryptoInNetWorth = false)).netWorth.totalMinor)
        assertEquals(221_000, balances("2026-12-15", CountingOptions(debtsInNetWorth = false)).netWorth.totalMinor)
    }

    @Test
    fun aMissingRateLeavesTheBalanceVisibleAndTheTotalMarkedIncomplete() {
        val foreign = accounts.map { if (it.id == "pension") it.copy(currency = "CAD") else it }
        val result = balances("2026-12-15", bookAccounts = foreign)
        assertEquals(-49_000, result.netWorth.totalMinor)
        assertEquals(mapOf("CAD" to 70_000L), result.netWorth.unconverted)
        assertFalse(result.netWorth.complete)
        assertEquals(70_000, result.byAccount["pension"])
        val converted =
            balances(
                "2026-12-15",
                bookAccounts = foreign,
                currency = CountingCurrency("USD", listOf(rate("USD", "CAD", "1.25", "2026-01-01"))),
            )
        assertEquals(7_000, converted.netWorth.totalMinor)
        assertTrue(converted.netWorth.approximate)
    }
}
