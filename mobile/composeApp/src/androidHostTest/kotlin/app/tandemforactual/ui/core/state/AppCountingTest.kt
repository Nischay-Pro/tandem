package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.UncategorizedOutflow
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.queued.QueuedBudgetEdit
import app.tandemforactual.data.queued.QueuedEditKind
import app.tandemforactual.data.queued.WaitingEdits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.withTimeout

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
    fun windowsFollowTheMonthStartAndBalancesCountEveryDateAsActualDoes() {
        assertEquals(CountingWindow("2026-12-25", "2026-12-28", soFar = true), counting.window("2026-12", "2026-12-28"))
        assertEquals(9_000, counting.flows(counting.window("2026-12", "2026-12-28")).spendingMinor)
        val balances = counting.balances("2026-12-20")
        assertEquals(610_300 - 9_000, balances.byAccount["checking"])
        assertEquals(0, balances.byAccount["savings"])
        val forecast = counting.forecastStart("2026-12-20")
        assertEquals(listOf("2026-12-28" to -9_000L), forecast.posted)
    }

    @Test
    fun theHolderKeepsTheLastCountingWhileTheSameBudgetRebuilds() {
        val scheduler = TestCoroutineScheduler()
        val holder = AppCountingHolder(CoroutineScope(StandardTestDispatcher(scheduler)))
        val calendar = MonthStart(1, previousWorkingDay = false)

        fun inputs(
            budget: String,
            rows: List<SearchableBudgetTransaction>,
            currency: String = "USD",
        ) = CountingInputs(budget, rows, records, emptyMap(), currency, emptyList(), calendar, "2026-12-20")

        val firstRows = listOf(row("groceries", -4_000, "food"))
        val first = inputs("home", firstRows)
        assertNull(holder.valueFor("home", "USD"))
        holder.load(first)
        scheduler.advanceUntilIdle()
        val built = holder.valueFor("home", "USD")
        assertEquals(4_000, built?.counting?.flows(CountingWindow("2026-12-01", "2026-12-31", soFar = false))?.spendingMinor)
        assertEquals(-4_000, built?.todayBalances?.byAccount?.get("checking"))

        holder.load(inputs("home", firstRows))
        holder.load(inputs("home", listOf(row("groceries", -4_000, "food"), row("coffee", -500, "food"))))
        assertSame(built, holder.valueFor("home", "USD"))
        scheduler.advanceUntilIdle()
        assertEquals(
            -4_500,
            holder
                .valueFor("home", "USD")
                ?.todayBalances
                ?.byAccount
                ?.get("checking"),
        )

        holder.load(inputs("work", firstRows, currency = "EUR"))
        assertNull(holder.valueFor("work", "EUR"))
        scheduler.advanceUntilIdle()
        assertEquals("work", holder.valueFor("work", "EUR")?.budgetId)
        assertNull(holder.valueFor("home", "USD"))
        assertFalse(first.sameAs(null))
    }

    @Test
    fun aSyncThatKeepsChangingTheRowsStillShowsEachFinishedCounting() {
        val calendar = MonthStart(1, previousWorkingDay = false)
        val seenWhileBuilding = mutableListOf<String?>()
        lateinit var holder: AppCountingHolder

        fun inputs(day: Int) =
            CountingInputs(
                "home",
                listOf(row("groceries", -4_000, "food")),
                records,
                emptyMap(),
                "USD",
                emptyList(),
                calendar,
                "2026-12-0$day",
            )

        holder =
            AppCountingHolder(CoroutineScope(Dispatchers.Default)) { next ->
                seenWhileBuilding += holder.valueFor("home", "USD")?.today
                if (next.today < "2026-12-05") holder.load(inputs(next.today.takeLast(1).toInt() + 1))
                next.build()
            }
        holder.load(inputs(1))
        runBlocking {
            withTimeout(10_000) { while (holder.valueFor("home", "USD")?.today != "2026-12-05") delay(10) }
        }
        assertEquals(listOf(null, "2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04"), seenWhileBuilding)
    }

    @Test
    fun aThrowingBuildKeepsTheLastCountingAndIsTriedAgainOnlyWhenAskedOrChanged() {
        val scheduler = TestCoroutineScheduler()
        var failures = 1
        val holder =
            AppCountingHolder(CoroutineScope(StandardTestDispatcher(scheduler))) { next ->
                if (failures-- > 0) error("no counting")
                next.build()
            }
        val calendar = MonthStart(1, previousWorkingDay = false)
        val inputs =
            CountingInputs(
                "home",
                listOf(row("groceries", -4_000, "food")),
                records,
                emptyMap(),
                "USD",
                emptyList(),
                calendar,
                "2026-12-20",
            )
        holder.load(inputs)
        scheduler.advanceUntilIdle()
        assertNull(holder.valueFor("home", "USD"))
        holder.retry()
        scheduler.advanceUntilIdle()
        val built = holder.valueFor("home", "USD")
        assertEquals(-4_000, built?.todayBalances?.byAccount?.get("checking"))
        failures = 1
        holder.load(
            CountingInputs("home", listOf(row("coffee", -500, "food")), records, emptyMap(), "USD", emptyList(), calendar, "2026-12-20"),
        )
        scheduler.advanceUntilIdle()
        assertSame(built, holder.valueFor("home", "USD"))
    }

    @Test
    fun aChangedCurrencyOrAClearedHolderShowsNoOldCounting() {
        val scheduler = TestCoroutineScheduler()
        val holder = AppCountingHolder(CoroutineScope(StandardTestDispatcher(scheduler)))
        holder.load(
            CountingInputs(
                "home",
                listOf(row("groceries", -4_000, "food")),
                records,
                emptyMap(),
                "USD",
                emptyList(),
                MonthStart(1, previousWorkingDay = false),
                "2026-12-20",
            ),
        )
        scheduler.advanceUntilIdle()
        assertEquals("home", holder.valueFor("home", "USD")?.budgetId)
        assertNull(holder.valueFor("home", "EUR"))
        holder.clear()
        assertNull(holder.valueFor("home", "USD"))
    }

    @Test
    fun equalAccountListsFromSeveralScreensDoNotRebuild() {
        val scheduler = TestCoroutineScheduler()
        val holder = AppCountingHolder(CoroutineScope(StandardTestDispatcher(scheduler)))
        val rows = listOf(row("groceries", -4_000, "food"))

        fun inputs(accounts: List<BudgetRecordEntity>) =
            CountingInputs(
                "home",
                rows,
                CountingRecordSet(records.categories, records.groups, records.payees, accounts),
                emptyMap(),
                "USD",
                emptyList(),
                MonthStart(1, previousWorkingDay = false),
                "2026-12-20",
            )

        holder.load(inputs(records.accounts))
        scheduler.advanceUntilIdle()
        val built = holder.valueFor("home", "USD")
        holder.load(inputs(records.accounts.toList()))
        scheduler.advanceUntilIdle()
        assertSame(built, holder.valueFor("home", "USD"))
    }

    @Test
    fun aWaitingAmountEditKeepsTheCountingAndAWaitingDeleteRebuildsIt() {
        val scheduler = TestCoroutineScheduler()
        val holder = AppCountingHolder(CoroutineScope(StandardTestDispatcher(scheduler)))
        val rows = listOf(row("groceries", -4_000, "food"))
        val amount = QueuedBudgetEdit(QueuedEditKind.SET_CATEGORY_AMOUNT, "food", null, null, "set")
        val delete = QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, "food", null, null, "delete")

        fun inputs(vararg edits: QueuedBudgetEdit) =
            CountingInputs(
                "home",
                rows,
                records,
                emptyMap(),
                "USD",
                emptyList(),
                MonthStart(1, previousWorkingDay = false),
                "2026-12-20",
                deletes = WaitingEdits(edits.toList()).deletes(),
            )

        holder.load(inputs())
        scheduler.advanceUntilIdle()
        val built = holder.valueFor("home", "USD")
        holder.load(inputs(amount))
        scheduler.advanceUntilIdle()
        assertSame(built, holder.valueFor("home", "USD"))
        holder.load(inputs(amount, delete))
        scheduler.advanceUntilIdle()
        assertNotSame(built, holder.valueFor("home", "USD"))
        assertEquals(
            setOf("food"),
            holder
                .valueFor("home", "USD")
                ?.counting
                ?.deletes
                ?.categoryIds,
        )
    }
}
