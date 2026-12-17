package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.accountKindOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountingSetupTest {
    private val accounts =
        listOf(
            record("account", "checking", "Checking", """{"type":"checking"}"""),
            record("account", "ira", "Roth IRA", """{"offbudget":1}"""),
            record("account", "coins", "Cold storage", """{"offbudget":1}"""),
            record("account", "house", "House", """{"offbudget":1,"official_name":"Home mortgage"}"""),
            record("account", "picked", "Bitcoin", """{"offbudget":1}"""),
            record("account", "bare", null, null),
        )

    private val records = CountingRecordSet(listOf(record("category", "food")), emptyList(), emptyList(), accounts)

    private fun setup(options: CountingOptions) =
        CountingSetup(options, mapOf("picked" to AccountKind.INVESTMENT), mapOf("coins" to AccountKind.CRYPTO))

    private fun row(
        id: String,
        amount: Long,
        account: String,
    ) = SearchableBudgetTransaction(id, "2026-12-05", account, "food", null, amount, null, null, null, null, null, false)

    private val rows =
        listOf(
            row("pay", 100_000, "checking"),
            row("ira", 200_000, "ira"),
            row("coins", 30_000, "coins"),
            row("house", -400_000, "house"),
            row("picked", 5_000, "picked"),
        )

    private fun netWorth(options: CountingOptions): Long =
        appCounting(rows, records, emptyMap(), "USD", emptyList(), MonthStart(1, false), setup(options))
            .balances("2026-12-20")
            .netWorth
            .totalMinor

    @Test
    fun eachAccountsClassComesFromItsChosenLinkedOrGuessedKind() {
        assertEquals(
            mapOf(
                "checking" to AccountClass.EVERYDAY,
                "ira" to AccountClass.RETIREMENT,
                "coins" to AccountClass.CRYPTO,
                "house" to AccountClass.DEBT,
                "picked" to AccountClass.INVESTMENT,
                "bare" to AccountClass.EVERYDAY,
            ),
            setup(CountingOptions()).accountClasses(accounts),
        )
    }

    @Test
    fun theBudgetsChoicesDecideWhatNetWorthCounts() {
        assertEquals(-65_000, netWorth(CountingOptions()))
        assertEquals(-265_000, netWorth(CountingOptions(retirementInNetWorth = false)))
        assertEquals(-95_000, netWorth(CountingOptions(cryptoInNetWorth = false)))
        assertEquals(-70_000, netWorth(CountingOptions(investmentsInNetWorth = false)))
        assertEquals(335_000, netWorth(CountingOptions(debtsInNetWorth = false)))
        val unset = appCounting(rows, records, emptyMap(), "USD", emptyList(), MonthStart(1, false))
        assertEquals(-65_000, unset.balances("2026-12-20").netWorth.totalMinor)
    }

    @Test
    fun theAccountListShowsTheKindsWorkedOutFromPlanning() {
        val kinds = liveAccountSummaries(accounts, linkedKinds = mapOf("coins" to AccountKind.CRYPTO)).associate { it.id to it.kind }
        assertEquals(AccountKind.CRYPTO, kinds["coins"])
        assertEquals(AccountKind.RETIREMENT, kinds["ira"])
        assertFalse(accountKindOf("coins", null, "Cold storage", emptyMap(), mapOf("coins" to AccountKind.CRYPTO)).chosen)
    }

    @Test
    fun aChangedChoiceRebuildsTheCounting() {
        val month = MonthStart(1, false)

        fun inputs(options: CountingOptions) =
            CountingInputs("budget", emptyList(), records, emptyMap(), "USD", emptyList(), month, "2026-12-20", setup(options))

        val first = inputs(CountingOptions())
        assertTrue(first.sameAs(first))
        assertFalse(first.sameAs(inputs(CountingOptions(cryptoInNetWorth = false))))
        assertEquals(CountingOptions(), ACTUAL_COUNTING.options)
    }
}
