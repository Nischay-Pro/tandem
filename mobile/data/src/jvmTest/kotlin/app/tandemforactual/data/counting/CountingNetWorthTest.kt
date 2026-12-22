package app.tandemforactual.data.counting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CountingNetWorthTest {
    private val accounts =
        listOf(
            account("checking"),
            account("card"),
            account("closed", closed = true),
            account("pension", offBudget = true, accountClass = AccountClass.RETIREMENT, currency = "CAD"),
            account("mortgage", offBudget = true, accountClass = AccountClass.DEBT),
        )

    private val rows =
        listOf(
            tx("open", 100_000, account = "checking", date = "2026-01-01", starting = true),
            tx("split", -3_000, account = "checking", date = "2026-02-10", parent = true),
            tx("line1", -1_000, "food", account = "checking", date = "2026-02-10"),
            tx("line2", -2_000, "rent", account = "checking", date = "2026-02-10"),
            tx("swipe", -4_000, "food", account = "card", date = "2026-01-20"),
            tx("old", 5_000, account = "closed", date = "2026-01-05"),
            tx("emptied", -5_000, account = "closed", date = "2026-02-28", transfer = "checking"),
            tx("emptied-in", 5_000, account = "checking", date = "2026-02-28", transfer = "closed"),
            tx("pension", 10_000, account = "pension", date = "2026-01-15"),
            tx("loan", -200_000, account = "mortgage", date = "2026-01-02"),
            tx("later", -999, account = "checking", date = "2026-03-20"),
            tx("deleted-account", 11, account = "gone", date = "2026-01-03"),
            tx("no-account", 7, account = null, date = "2026-01-03"),
        )

    private val rates = CountingCurrency("USD", listOf(rate("CAD", "USD", "0.5", "2026-01-01")))

    private fun history(
        ends: List<String>,
        options: CountingOptions = CountingOptions(),
        currency: CountingCurrency = rates,
    ) = Counting.netWorthHistory(book(rows, accounts), ends, "2026-03-15", currency, options)

    @Test
    fun eachDaySplitsAccountsIntoAssetsAndDebtsLikeActualsNetWorthReport() {
        val months = history(listOf("2026-02-28", "2026-01-31", "2026-03-15", "2026-01-31"))
        assertEquals(listOf("2026-01-31", "2026-02-28", "2026-03-15"), months.map { it.through })
        val january = months[0]
        assertEquals(100_000 + 5_000 + 5_000L, january.assets.totalMinor)
        assertEquals(204_000, january.debts.totalMinor)
        assertEquals(-94_000, january.netMinor)
        assertTrue(january.assets.approximate)
        assertEquals(102_000 + 5_000L, months[1].assets.totalMinor)
        assertEquals(-97_000, months[1].netMinor)
        assertEquals(months[1].netMinor, months[2].netMinor)
    }

    @Test
    fun todayMatchesTheBalancesNetWorthAndClosedAccountsDropOut() {
        val closedWithMoney = rows.filterNot { it.id == "emptied" }
        val book = book(closedWithMoney, accounts)
        val today = Counting.netWorthHistory(book, listOf("2026-03-15"), "2026-03-15", rates, CountingOptions()).single()
        val past = Counting.netWorthHistory(book, listOf("2026-03-14"), "2026-03-15", rates, CountingOptions()).single()
        val balances = Counting.balancesThrough(book, "2026-03-15", "2026-03-15", rates, CountingOptions())
        assertEquals(balances.netWorth.totalMinor, today.netMinor)
        assertEquals(5_000, past.netMinor - today.netMinor)
    }

    @Test
    fun theWhatCountsOptionsAndMissingRatesApplyAsForBalances() {
        val noDebts = history(listOf("2026-01-31"), CountingOptions(debtsInNetWorth = false)).single()
        assertEquals(4_000, noDebts.debts.totalMinor)
        val noRate = history(listOf("2026-01-31"), currency = USD).single()
        assertEquals(setOf("CAD"), noRate.missingRates)
        assertEquals(mapOf("CAD" to 10_000L), noRate.assets.unconverted)
        val owing = book(listOf(tx("owe", -10_000, account = "pension", date = "2026-01-15")), accounts)
        val owed = Counting.netWorthHistory(owing, listOf("2026-01-31"), "2026-03-15", USD, CountingOptions()).single()
        assertEquals(mapOf("CAD" to 10_000L), owed.debts.unconverted)
        assertEquals(setOf("CAD"), owed.missingRates)
    }

    @Test
    fun accountsTotalAddsTheChosenAccountsInTheBudgetsCurrency() {
        val book = book(rows, accounts)
        val balances = Counting.balancesThrough(book, "2026-03-15", "2026-03-15", rates, CountingOptions())
        assertEquals(
            CountedMoney(102_000 - 4_000 + 5_000, emptyMap(), approximate = true),
            Counting.accountsTotal(book, balances, listOf("checking", "card", "pension", "gone"), "2026-03-15", rates),
        )
        val missing = Counting.accountsTotal(book, balances, listOf("pension"), "2026-03-15", USD)
        assertEquals(mapOf("CAD" to 10_000L), missing.unconverted)
    }
}
