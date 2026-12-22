package app.tandemforactual.data.counting

import app.tandemforactual.data.planning.AccountKind
import kotlin.test.Test
import kotlin.test.assertEquals

class CountingTotalsSwitchesTest {
    private val accounts =
        listOf(
            account("checking", accountClass = AccountKind.BANK.accountClass),
            account("card", accountClass = AccountKind.CREDIT_CARD.accountClass),
            account("brokerage", offBudget = true, accountClass = AccountKind.INVESTMENT.accountClass),
            account("ira", offBudget = true, accountClass = AccountKind.RETIREMENT.accountClass),
            account("coins", offBudget = true, accountClass = AccountKind.CRYPTO.accountClass),
            account("loan", offBudget = true, accountClass = AccountKind.LOAN.accountClass),
            account("mortgage", offBudget = true, accountClass = AccountKind.MORTGAGE.accountClass),
        )

    private val rows =
        listOf(
            tx("pay", 500_000, "salary"),
            tx("card", -20_000, account = "card"),
            tx("brokerage", 100_000, account = "brokerage"),
            tx("ira", 200_000, account = "ira"),
            tx("coins", 30_000, account = "coins"),
            tx("loan", -40_000, account = "loan"),
            tx("mortgage", -300_000, account = "mortgage"),
            tx("food", -10_000, "food"),
            tx("gift", -2_500, "gifts"),
            tx("to-ira", -50_000, "rent", transfer = "ira"),
            tx("from-checking", 50_000, account = "ira", transfer = "checking"),
        )

    private fun netWorth(options: CountingOptions): Long =
        Counting
            .balancesThrough(book(rows, accounts), "2026-12-31", "2026-12-31", USD, options)
            .netWorth
            .totalMinor

    private fun spending(options: CountingOptions): Long = flows(rows, options, accounts = accounts).spendingMinor

    @Test
    fun withEverySwitchOnEveryAccountCountsAsInActual() {
        assertEquals(437_500 - 20_000 + 100_000 + 250_000 + 30_000 - 40_000 - 300_000, netWorth(CountingOptions()))
        assertEquals(62_500, spending(CountingOptions()))
    }

    @Test
    fun eachNetWorthSwitchLeavesOutItsAccounts() {
        val all = netWorth(CountingOptions())
        assertEquals(all - 250_000, netWorth(CountingOptions(retirementInNetWorth = false)))
        assertEquals(all - 30_000, netWorth(CountingOptions(cryptoInNetWorth = false)))
        assertEquals(all - 100_000, netWorth(CountingOptions(investmentsInNetWorth = false)))
        assertEquals(all + 340_000, netWorth(CountingOptions(debtsInNetWorth = false)))
    }

    @Test
    fun netWorthSwitchesDontChangeSpending() {
        assertEquals(62_500, spending(CountingOptions(false, false, false, false, true, true)))
    }

    @Test
    fun eachSpendingSwitchLeavesOutItsRows() {
        assertEquals(12_500, spending(CountingOptions(offBudgetTransfersAsSpending = false)))
        assertEquals(60_000, spending(CountingOptions(hiddenCategoriesInSpending = false)))
        assertEquals(10_000, spending(CountingOptions(offBudgetTransfersAsSpending = false, hiddenCategoriesInSpending = false)))
    }

    @Test
    fun spendingSwitchesDontChangeNetWorth() {
        assertEquals(netWorth(CountingOptions()), netWorth(CountingOptions(true, true, true, true, false, false)))
    }

    @Test
    fun eachKindSitsInItsNetWorthClass() {
        assertEquals(
            mapOf(
                AccountKind.BANK to AccountClass.EVERYDAY,
                AccountKind.SAVINGS to AccountClass.EVERYDAY,
                AccountKind.CREDIT_CARD to AccountClass.EVERYDAY,
                AccountKind.CASH to AccountClass.EVERYDAY,
                AccountKind.INVESTMENT to AccountClass.INVESTMENT,
                AccountKind.RETIREMENT to AccountClass.RETIREMENT,
                AccountKind.CRYPTO to AccountClass.CRYPTO,
                AccountKind.LOAN to AccountClass.DEBT,
                AccountKind.MORTGAGE to AccountClass.DEBT,
                AccountKind.OTHER to AccountClass.EVERYDAY,
            ),
            AccountKind.entries.associateWith { it.accountClass },
        )
    }
}
