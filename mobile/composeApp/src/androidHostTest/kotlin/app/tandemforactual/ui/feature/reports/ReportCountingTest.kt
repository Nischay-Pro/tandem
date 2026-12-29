package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.flow.CashFlowSource
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.queued.QueuedBudgetEdit
import app.tandemforactual.data.queued.QueuedEditKind
import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.CountingSetup
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset
import app.tandemforactual.ui.core.state.appCounting
import app.tandemforactual.ui.core.state.record
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.serialization.json.jsonPrimitive

class ReportCountingTest {
    private fun row(
        id: String,
        amount: Long,
        category: String? = null,
        payee: String? = null,
        date: String = "2026-12-05",
        account: String = "checking",
    ) = SearchableBudgetTransaction(id, date, account, category, payee, amount, null, null, null, null, null, payee != null)

    private val rows =
        listOf(
            row("pay", 165_000, "salary", date = "2026-12-01"),
            row("bonus", 20_000, "bonus", date = "2026-12-02"),
            row("opening", 900_000, "starting", date = "2026-12-01"),
            row("groceries", -4_000, "food", date = "2026-12-03"),
            row("move", -20_000, payee = "toSavings", date = "2026-12-04"),
            row("invest", -30_000, "saving", payee = "toBrokerage"),
            row("loose", -700, date = "2026-12-06"),
            row("refund", 1_000, "food", date = "2026-12-07"),
            row("dividend", 5_000, "salary", account = "brokerage"),
            row("october", -2_000, "food", date = "2026-10-10"),
            row("later", -9_000, "food", date = "2026-12-28"),
        )

    private val counting =
        appCounting(
            rows,
            CountingRecordSet(
                listOf(
                    record("category", "salary", json = """{"cat_group":"income"}"""),
                    record("category", "bonus", json = """{"cat_group":"living","is_income":1}"""),
                    record("category", "starting", json = """{"cat_group":"income","name":"Starting Balances"}"""),
                    record("category", "food", json = """{"cat_group":"living"}"""),
                    record("category", "saving", json = """{"cat_group":"living"}"""),
                ),
                listOf(record("category_group", "income", json = """{"is_income":1}""")),
                listOf(
                    record("payee", "toSavings", json = """{"transfer_acct":"savings"}"""),
                    record("payee", "toBrokerage", json = """{"transfer_acct":"brokerage"}"""),
                ),
                listOf(
                    record("account", "checking", json = "{}"),
                    record("account", "savings", json = "{}"),
                    record("account", "brokerage", json = """{"offbudget":true}"""),
                ),
            ),
            emptyMap(),
            "USD",
            emptyList(),
            MonthStart(1, previousWorkingDay = false),
        )

    private val names = mapOf("food" to "Food", "saving" to "Saving")

    @Test
    fun spendingByCategoryEqualsTheCountingModule() {
        val window = createReportWindow("2026-12", ReportPeriodMode.MONTH, 1)!!
        val reports = countedReports(counting, window, "2026-12-15", names, "Unnamed")
        val flows = counting.flows(CountingWindow("2026-12-01", "2026-12-15", soFar = true))

        assertEquals(flows, reports.flows)
        assertEquals(flows.spendingMinor, reports.categories.sumOf(CategorySpendingPoint::spendingMinor))
        assertEquals(listOf("Saving", "Food"), reports.categories.map(CategorySpendingPoint::category))
        assertEquals(33_000, flows.spendingMinor)
    }

    @Test
    fun barsAreNetSoTheSummaryIsTheirSumAndTheModulesSpending() {
        val window = createReportWindow("2026-11", ReportPeriodMode.MONTH, 1)!!
        val refunded =
            appCountingWith(
                listOf(
                    row("a", -4_000, "food", date = "2026-11-03"),
                    row("b", 6_000, "saving", date = "2026-11-04"),
                    row("c", -1_000, "nameless", date = "2026-11-05"),
                ),
            )
        val reports = countedReports(refunded, window, "2026-12-15", names, "Unnamed")
        val data = ReportDataBundle(reports.categories, reports.monthly, reports.monthly, emptyList(), emptyList(), null)
        val flows = refunded.flows(refunded.window("2026-11", "2026-12-15"))

        assertEquals(-1_000, flows.spendingMinor)
        assertEquals(listOf(4_000L, 1_000L, -6_000L), reports.categories.map(CategorySpendingPoint::spendingMinor))
        assertEquals(listOf("Food", "Unnamed", "Saving"), reports.categories.map(CategorySpendingPoint::category))
        assertEquals(
            categorySpendingSummary(flows.spendingMinor, reports.categories.size, data::money, ::formatInteger),
            reportSummary(ReportKind.SPENDING_BY_CATEGORY, data),
        )
    }

    @Test
    fun aCategoryThatNetsToNothingIsNotListedOrCounted() {
        val window = createReportWindow("2026-11", ReportPeriodMode.MONTH, 1)!!
        val moved =
            appCountingWith(
                listOf(
                    row("a", -4_000, "food", date = "2026-11-03"),
                    row("b", -500, "saving", date = "2026-11-04"),
                    row("c", 500, "saving", date = "2026-11-04"),
                ),
            )

        val categories = countedReports(moved, window, "2026-12-15", names, "Unnamed").categories

        assertEquals(listOf("Food"), categories.map(CategorySpendingPoint::category))
    }

    @Test
    fun incomeAndSpendingEachMonthEqualTheCountingModule() {
        val window = createReportWindow("2026-12", ReportPeriodMode.RANGE, 3)!!
        val monthly = countedMonthlyPoints(counting, window, "2026-12-15")

        assertEquals(listOf("2026-10", "2026-11", "2026-12"), monthly.map(MonthlyMoneyPoint::monthId))
        monthly.forEach { point ->
            val flows = counting.flows(counting.window(point.monthId, "2026-12-15"))
            assertEquals(flows.incomeMinor, point.incomeMinor)
            assertEquals(flows.spendingMinor, point.spendingMinor)
        }
        assertEquals(185_000, monthly.last().incomeMinor)
        assertEquals(countedReports(counting, window, "2026-12-15", names, "Unnamed").monthly, monthly)
    }

    @Test
    fun allTimeStartsAtTheFirstCountedMonth() {
        val window = createReportHistoryWindow(listOf("2026-01"), "2026-12-31")!!
        val monthly = countedMonthlyPoints(counting, window, "2026-12-31")

        assertEquals("2026-10", monthly.first().monthId)
        val whole = counting.flows(CountingWindow(window.startDate, "2026-12-31", soFar = false))
        assertEquals(whole.spendingMinor, monthly.sumOf { it.spendingMinor })
        assertEquals(emptyList(), countedMonthlyPoints(appCountingWith(emptyList()), window, "2026-12-31"))
    }

    @Test
    fun windowsFollowTheMonthStartAndStopAtToday() {
        val start = MonthStart(25, previousWorkingDay = false)
        val month = createReportWindow("2026-12", ReportPeriodMode.MONTH, 1)!!
        val range = createReportWindow("2026-12", ReportPeriodMode.RANGE, ReportRangePreset.YEAR_TO_DATE, "2026-12-15")!!

        assertEquals(CountingWindow("2026-12-25", "2027-01-24", soFar = false), reportCountingWindow(month, start, "2027-02-01"))
        assertEquals(CountingWindow("2026-01-25", "2026-12-15", soFar = true), reportCountingWindow(range, start, "2026-12-15"))
    }

    @Test
    fun moneyFlowCountsWhatTheCountingModuleCounts() {
        val flowRows =
            listOf(
                row("pay", 165_000, "salary", "employer", "2026-12-01"),
                row("food", -4_000, "food", date = "2026-12-03"),
                row("euro", -1_000, "food", date = "2026-12-03", account = "euro"),
            )
        val records =
            CountingRecordSet(
                listOf(
                    record("category", "salary", json = """{"name":"Salary","group_id":"income"}"""),
                    record("category", "food", json = """{"name":"Food","group_id":"living"}"""),
                ),
                listOf(
                    record("category-group", "income", json = """{"name":"Income","is_income":1}"""),
                    record("category-group", "living", json = """{"name":"Living"}"""),
                ),
                listOf(record("payee", "employer", json = """{"name":"Employer"}""")),
                listOf(record("account", "checking", json = "{}"), record("account", "euro", json = "{}")),
            )
        val flowCounting = appCounting(flowRows, records, mapOf("euro" to "EUR"), "USD", emptyList(), MonthStart(1, false))
        val window = createReportWindow("2026-12", ReportPeriodMode.MONTH, 1)!!
        val query = CashFlowQuery(window, "2026-12-15", CashFlowSource.PAYEES, maxNodes = 10)
        val counted = countedCashFlow(flowCounting, records.sources(), query)

        assertEquals(
            165_000,
            counted.flow.links
                .filter { it.to == "income" }
                .sumOf { it.amount },
        )
        assertEquals(4_000, counted.flow.value("category:food"))
        assertEquals("Employer", counted.flow.node("payee:employer")?.name)
        assertEquals(mapOf("EUR" to -1_000L), counted.unconverted)
    }

    @Test
    fun moneyFlowLeavesOutCategoriesAndGroupsWaitingToBeDeleted() {
        val records =
            CountingRecordSet(
                listOf(
                    record("category", "old", json = """{"name":"Old","group_id":"gone"}"""),
                    record("category", "food", json = """{"name":"Food","group_id":"living"}"""),
                ),
                listOf(record("category-group", "gone", json = "{}"), record("category-group", "living", json = "{}")),
                emptyList(),
                emptyList(),
            )
        val waiting =
            WaitingEdits(
                listOf(
                    QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, "old", "food", null, "category"),
                    QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY_GROUP, "gone", null, null, "group"),
                ),
            )
        val shown = records.sources().withoutWaitingDeletes(waiting)

        assertEquals(listOf("food"), shown.categories.map { it.getValue("id").jsonPrimitive.content })
        assertEquals(listOf("living"), shown.groups.map { it.getValue("id").jsonPrimitive.content })
        assertEquals(records.sources(), records.sources().withoutWaitingDeletes(WaitingEdits()))
    }

    private fun appCountingWith(rows: List<SearchableBudgetTransaction>) =
        appCounting(
            rows,
            CountingRecordSet(
                listOf("food", "saving", "nameless").map { record("category", it, json = "{}") },
                emptyList(),
                emptyList(),
                emptyList(),
            ),
            emptyMap(),
            "USD",
            emptyList(),
            MonthStart(1, false),
        )

    @Test
    fun theReportsCacheKeepsEachSetOfCountingChoicesApart() {
        val window = ReportWindow("2026-12-01", "2026-12-31", "2026-12", "2026-12", listOf("2026-12"))

        fun key(counting: ReportCountingKey) = reportsCacheKey("budget", window, window, mapOf("food" to "Food"), 0, counting)

        val actual = ReportCountingKey(CountingOptions(), mapOf("coins" to AccountClass.EVERYDAY))
        val crypto = actual.copy(accountClasses = mapOf("coins" to AccountClass.CRYPTO))
        assertEquals(key(actual), key(ReportCountingKey(CountingOptions(), mapOf("coins" to AccountClass.EVERYDAY))))
        assertNotEquals(key(actual), key(actual.copy(options = CountingOptions(cryptoInNetWorth = false))))
        assertNotEquals(key(actual), key(crypto))
        assertNotEquals(key(crypto), key(crypto.copy(accountClasses = mapOf("coins" to AccountClass.INVESTMENT))))
    }

    @Test
    fun figuresAreKeyedByTheCountingTheyCameFrom() {
        val accounts =
            listOf(
                record("account", "checking", "Checking", """{"id":"checking"}"""),
                record("account", "roth", "Roth IRA", """{"id":"roth"}"""),
            )
        val setup = CountingSetup(CountingOptions(debtsInNetWorth = false), emptyMap(), emptyMap())
        val counting =
            appCounting(
                emptyList(),
                CountingRecordSet(emptyList(), emptyList(), emptyList(), accounts),
                emptyMap(),
                "USD",
                emptyList(),
                MonthStart(1, false),
                setup,
            )

        val key = counting.reportCountingKey()

        assertEquals(ReportCountingKey(setup.options, setup.accountClasses(accounts)), key)
        assertEquals(mapOf("checking" to AccountClass.EVERYDAY, "roth" to AccountClass.RETIREMENT), key.accountClasses)
    }
}
