package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.MonthStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler

class NetWorthCountingTest {
    private val calendar = MonthStart(1, previousWorkingDay = false)

    private val records =
        CountingRecordSet(
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(
                record("account", "bank", json = "{}"),
                record("account", "card", json = "{}"),
                record("account", "old", json = """{"closed":1}"""),
                record("account", "euro", json = """{"offbudget":1}"""),
            ),
        )

    private fun row(
        id: String,
        account: String,
        date: String,
        amount: Long,
    ) = SearchableBudgetTransaction(id, date, account, null, null, amount, null, null, null, null, null, false)

    private val rows =
        listOf(
            row("opening", "bank", "2026-10-05", 600),
            row("swipe", "card", "2026-10-10", -200),
            row("refund", "card", "2026-11-20", -100),
            row("pay", "bank", "2026-12-02", 400),
            row("savings", "old", "2026-09-01", 1_000),
            row("closing", "old", "2026-10-30", -1_000),
            row("euros", "euro", "2026-10-01", 500),
        )

    private fun counting(
        monthStart: MonthStart = calendar,
        rates: List<ExchangeRate> = listOf(ExchangeRate("EUR", "USD", "2", "2026-01-01")),
    ) = appCounting(rows, records, mapOf("euro" to "EUR"), "USD", rates, monthStart)

    @Test
    fun eachMonthClosesWithTheCountingModulesNetWorth() {
        val months = counting().netWorthByMonth(listOf("2026-11", "2026-09", "2026-10", "2026-12", "2027-01"), "2026-12-03")
        assertEquals(listOf("2026-09", "2026-10", "2026-11", "2026-12"), months.map(MonthNetWorth::monthId))
        assertEquals(listOf(1_000L, 1_400L, 1_300L, 1_700L), months.map(MonthNetWorth::netMinor))
        assertEquals(1_600, months[1].assetsMinor)
        assertEquals(200, months[1].debtsMinor)
        assertEquals(
            counting().balances("2026-12-03").netWorth.totalMinor,
            months.last().netMinor,
        )
    }

    @Test
    fun monthsFollowTheMonthStartSetting() {
        val payday = counting(MonthStart(25, previousWorkingDay = false))
        val months = payday.netWorthByMonth(recentMonthIds(payday.monthStart.monthOf("2026-12-03"), 3), "2026-12-03")
        assertEquals(listOf("2026-09", "2026-10", "2026-11"), months.map(MonthNetWorth::monthId))
        assertEquals(listOf(2_400L, 1_300L, 1_700L), months.map(MonthNetWorth::netMinor))
    }

    @Test
    fun aCurrencyWithoutARateIsNamedNotDropped() {
        val month = counting(rates = emptyList()).netWorthByMonth(listOf("2026-12"), "2026-12-03").single()
        assertEquals(setOf("EUR"), month.missingRates)
        assertEquals(700, month.netMinor)
    }

    @Test
    fun accountTotalsAddTheChosenAccountsInTheBudgetsCurrency() {
        val rates = listOf(ExchangeRate("EUR", "USD", "2", "2026-01-01"))
        val built = CountingInputs("home", rows, records, mapOf("euro" to "EUR"), "USD", rates, calendar, "2026-12-03").build()
        val total = built.accountsTotal(listOf("bank", "card", "euro"))
        assertEquals(1_700, total.totalMinor)
        assertEquals(true, total.approximate)
        assertEquals(0, built.accountsTotal(listOf("old")).totalMinor)
    }

    @Test
    fun aGroupTotalAddsItsRowsWhateverTheirSplitsPartsAddUpTo() {
        val rates = listOf(ExchangeRate("EUR", "USD", "2", "2026-01-01"))
        val built = CountingInputs("home", rows, records, mapOf("euro" to "EUR"), "USD", rates, calendar, "2026-12-03").build()
        val rows = built.todayBalances.byAccount.filterKeys { it in listOf("bank", "card", "euro") }
        assertEquals(built.accountsTotal(rows.keys).totalMinor, built.groupTotal(rows).totalMinor)
        val whole = rows + ("bank" to rows.getValue("bank") - 300)
        assertEquals(built.accountsTotal(rows.keys).totalMinor - 300, built.groupTotal(whole).totalMinor)
        assertEquals(0, built.groupTotal(emptyMap()).totalMinor)
    }

    @Test
    fun aBuildThatFinishesAfterANewerOneLandedIsDropped() {
        val holder = AppCountingHolder(CoroutineScope(StandardTestDispatcher(TestCoroutineScheduler())))

        fun built(today: String) = CountingInputs("home", rows, records, emptyMap(), "USD", emptyList(), calendar, today).build()

        val newer = built("2026-12-03")
        runBlocking {
            holder.land(2, newer)
            holder.land(1, built("2026-11-01"))
        }
        assertSame(newer, holder.valueFor("home"))
        assertNull(holder.valueFor("work"))
    }
}
