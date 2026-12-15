package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.UncategorizedOutflow
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.MonthStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

class AppCountingTest {
    private val records =
        CountingRecordSet(
            listOf(
                record("category", "salary", json = """{"cat_group":"income"}"""),
                record("category", "food", json = """{"cat_group":"living"}"""),
                record("category", "bare"),
            ),
            listOf(record("category_group", "income", json = """{"is_income":1}""")),
            listOf(
                record("payee", "toSavings", json = """{"name":"","transfer_acct":"savings"}"""),
                record("payee", "toBrokerage", json = """{"name":"","transfer_acct":"brokerage"}"""),
                record("payee", "opening", json = """{"name":"Starting Balance"}"""),
            ),
            listOf(
                record("account", "checking", json = "{}"),
                record("account", "savings", json = "{}"),
                record("account", "euro", json = "{}"),
                record("account", "brokerage", json = """{"offbudget":1}"""),
            ),
        )

    private fun row(
        id: String,
        amount: Long,
        category: String? = null,
        payee: String? = null,
        account: String = "checking",
        date: String = "2026-12-05",
    ) = SearchableBudgetTransaction(id, date, account, category, payee, amount, null, null, null, null, null, payee != null)

    private val counting =
        appCounting(
            listOf(
                row("pay", 165_000, "salary"),
                row("open", 500_000, payee = "opening"),
                row("groceries", -4_000, "food"),
                row("move", -20_000, payee = "toSavings"),
                row("invest", -30_000, "food", payee = "toBrokerage"),
                row("loose", -700),
                row("euros", -1_000, "food", account = "euro"),
                row("late", -9_000, "food", date = "2026-12-28"),
            ),
            records,
            mapOf("euro" to "EUR", "checking" to "USD"),
            "USD",
            listOf(ExchangeRate("EUR", "USD", "2", "2026-01-01")),
            MonthStart(25, previousWorkingDay = false),
        )

    @Test
    fun readsTheBudgetsRecordsByTheCountingRules() {
        val flows = counting.flows(CountingWindow("2026-12-01", "2026-12-20", soFar = false))
        assertEquals(165_000, flows.incomeMinor)
        assertEquals(mapOf("food" to 36_000L), flows.spendingByCategory)
        assertEquals(UncategorizedOutflow(1, 700), flows.uncategorizedOutflow)
        assertEquals(true, flows.approximate)
        assertEquals(
            flows.spendingMinor,
            counting
                .rows(flows.window)
                .rows
                .filter { it.transaction.categoryId == "food" }
                .sumOf { -it.amountMinor },
        )
    }

    @Test
    fun windowsFollowTheMonthStartAndBalancesCountToday() {
        assertEquals(CountingWindow("2026-12-25", "2026-12-28", soFar = true), counting.window("2026-12", "2026-12-28"))
        assertEquals(9_000, counting.flows(counting.window("2026-12", "2026-12-28")).spendingMinor)
        val balances = counting.balances("2026-12-20")
        assertEquals(610_300, balances.byAccount["checking"])
        assertEquals(0, balances.byAccount["savings"])
    }

    @Test
    fun theHolderBuildsOncePerChangeOfTheLoadedData() {
        val holder = AppCountingHolder(CoroutineScope(Dispatchers.Unconfined))
        val rows = listOf(row("groceries", -4_000, "food"))
        val usd = emptyMap<String, String>()
        val rates = emptyList<ExchangeRate>()
        val calendar = MonthStart(1, previousWorkingDay = false)
        val inputs = CountingInputs(rows, records, usd, "USD", rates, calendar)

        assertNull(holder.valueFor(inputs))
        holder.load(inputs)
        val built = holder.valueFor(inputs)
        assertEquals(4_000, built?.flows(CountingWindow("2026-12-01", "2026-12-31", soFar = false))?.spendingMinor)
        holder.load(CountingInputs(rows, records, usd, "USD", rates, calendar))
        assertSame(built, holder.valueFor(inputs))
        assertNull(holder.valueFor(CountingInputs(rows.toList(), records, usd, "USD", rates, calendar)))
        assertNull(holder.valueFor(CountingInputs(rows, records, usd, "EUR", rates, calendar)))
        assertFalse(inputs.sameAs(null))
    }

    @Test
    fun balancesAreCountedOncePerDay() {
        assertSame(counting.balances("2026-12-20"), counting.balances("2026-12-20"))
        assertEquals(0, counting.balances("2026-11-01").byAccount["checking"])
    }
}
