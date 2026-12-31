package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class CustomReportsTest {
    private val today = "2026-12-17"
    private val usd = CountingCurrency("USD", emptyList())

    private fun run(
        report: CustomReport,
        release: ActualRelease = ActualRelease.ACTUAL_26_12,
    ) = CustomReports.run(report, REPORT_TRANSACTIONS, reportBook(), usd, today, release)

    private fun report(
        balance: ReportBalance = ReportBalance.PAYMENT,
        grouping: ReportGrouping = ReportGrouping.CATEGORY,
        range: ReportRange = ReportRange.LAST_6_MONTHS,
        options: ReportOptions = ReportOptions(),
    ) = CustomReport("r", "R", range, grouping, balance, options = options)

    private fun CustomReportResult.figures() = rows.map { (it.special?.name ?: it.key) to it.totalMinor }

    @Test
    fun lastMonthEndsWithLastMonthFrom271() {
        val report = CustomReport("r", "R", ReportRange.LAST_MONTH, options = ReportOptions(includeCurrentInterval = true))
        val previous = "2016-12-01" to "2016-12-31"
        for (release in listOf(ActualRelease.ACTUAL_26_11, ActualRelease.ACTUAL_26_12)) {
            assertEquals("2016-12-01" to "2017-01-31", report.dates("2017-01-15", release = release))
            assertEquals("2016-12-01" to "2017-01-31", report.dates("2017-01-15", "2017-01-01", release = release))
        }
        assertEquals(previous, report.dates("2017-01-15", release = ActualRelease.ACTUAL_27_1))
        assertEquals(previous, report.dates("2017-01-15", "2017-01-01", release = ActualRelease.ACTUAL_27_1))
        assertEquals("2016-12-10" to "2016-12-31", report.dates("2017-01-15", "2016-12-10", release = ActualRelease.ACTUAL_27_1))
    }

    @Test
    fun resolvesEachRangeAsActualDoes() {
        fun dates(
            range: ReportRange,
            start: String? = null,
            end: String? = null,
            include: Boolean = true,
        ) = CustomReport("r", "R", range, startDate = start, endDate = end, options = ReportOptions(include)).dates("2026-11-21")
        assertEquals("2026-11-01" to "2026-11-30", dates(ReportRange.THIS_MONTH))
        assertEquals("2026-10-01" to "2026-11-30", dates(ReportRange.LAST_MONTH))
        assertEquals("2026-10-01" to "2026-10-31", dates(ReportRange.LAST_MONTH, include = false))
        assertEquals("2026-08-01" to "2026-11-30", dates(ReportRange.LAST_3_MONTHS))
        assertEquals("2026-08-01" to "2026-10-31", dates(ReportRange.LAST_3_MONTHS, include = false))
        assertEquals("2026-05-01" to "2026-11-30", dates(ReportRange.LAST_6_MONTHS))
        assertEquals("2025-11-01" to "2026-11-30", dates(ReportRange.LAST_12_MONTHS))
        assertEquals("2026-01-01" to "2026-11-21", dates(ReportRange.YEAR_TO_DATE))
        assertEquals("2025-01-01" to "2025-12-31", dates(ReportRange.LAST_YEAR))
        assertEquals("2026-02-01" to "2026-03-31", dates(ReportRange.CUSTOM, "2026-03-15", "2026-02-10"))
        assertEquals("2026-02-01" to "2026-11-30", dates(ReportRange.CUSTOM, "2026-02-10"))
        assertEquals("2026-11-01" to "2026-11-30", dates(ReportRange.CUSTOM))
        val custom =
            CustomReport("r", "R", ReportRange.CUSTOM, startDate = "2025-03-15", endDate = "2026-05-10", interval = ReportInterval.YEARLY)
        assertEquals("2025-01-01" to "2026-12-31", custom.dates("2026-11-21"))
        val ytd = CustomReport("r", "R", ReportRange.YEAR_TO_DATE)
        assertEquals("2026-05-20" to "2026-11-21", ytd.dates("2026-11-21", "2026-05-20"))
        assertEquals("2027-01-01" to "2026-11-21", ytd.dates("2026-11-21", "2027-01-01"))
        assertEquals("2026-01-01".."2026-12-31", ytd.copy(interval = ReportInterval.YEARLY).countedDates("2026-01-01" to "2026-11-21"))
        assertEquals("2026-01-01".."2026-11-30", ytd.countedDates("2026-01-01" to "2026-11-21"))
        assertEquals(
            listOf(ReportRange.LAST_WEEK, ReportRange.LAST_3_MONTHS, ReportRange.LAST_6_MONTHS, ReportRange.LAST_12_MONTHS),
            ReportRange.entries.filter { report(range = it).includeCurrentEditable },
        )
    }

    @Test
    fun widensAtMonthAndYearEdges() {
        val leap = CustomReport("r", "R", ReportRange.CUSTOM, startDate = "2024-02-10", endDate = "2024-02-12")
        assertEquals("2024-02-01" to "2024-02-29", leap.dates("2026-11-21"))
        val lastMonth = CustomReport("r", "R", ReportRange.LAST_MONTH, options = ReportOptions(false))
        assertEquals("2026-12-01" to "2026-12-31", lastMonth.dates("2027-01-03"))
        assertEquals("2026-12-01" to "2027-01-31", lastMonth.copy(options = ReportOptions()).dates("2027-01-03"))
    }

    @Test
    fun offersTheRangesActualPairsWithEachInterval() {
        val offered = ReportInterval.entries.associateWith { interval -> ReportRange.entries.filter(interval::offers).map { it.ordinal } }
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 14), offered.getValue(ReportInterval.DAILY))
        assertEquals((0..7) + (10..14), offered.getValue(ReportInterval.WEEKLY))
        assertEquals((2..14).toList(), offered.getValue(ReportInterval.MONTHLY))
        assertEquals(listOf(4, 5) + (8..14), offered.getValue(ReportInterval.QUARTERLY))
        assertEquals((10..14).toList(), offered.getValue(ReportInterval.YEARLY))
        val thisMonth = CustomReport("r", "R", ReportRange.THIS_MONTH)
        assertEquals(ReportRange.YEAR_TO_DATE, thisMonth.withInterval(ReportInterval.YEARLY).range)
        assertEquals(ReportRange.LAST_12_MONTHS, thisMonth.withInterval(ReportInterval.QUARTERLY).range)
        assertEquals(ReportRange.THIS_MONTH, thisMonth.withInterval(ReportInterval.MONTHLY).range)
        assertEquals(ReportRange.THIS_MONTH, thisMonth.withInterval(ReportInterval.DAILY).range)
        assertEquals(ReportRange.LAST_3_MONTHS, thisMonth.copy(range = ReportRange.LAST_6_MONTHS).withInterval(ReportInterval.WEEKLY).range)
        assertEquals(ReportInterval.MONTHLY, thisMonth.withInterval(ReportInterval.MONTHLY).interval)
        assertEquals(ReportRange.LAST_YEAR, thisMonth.copy(range = ReportRange.LAST_YEAR).withInterval(ReportInterval.YEARLY).range)
        assertEquals(ReportRange.LAST_6_MONTHS, ReportInterval.MONTHLY.defaultRange)
        assertEquals(ReportRange.THIS_MONTH, ReportInterval.DAILY.defaultRange)
        assertEquals(
            listOf(false, true),
            listOf(ActualRelease.ACTUAL_26_11, ActualRelease.ACTUAL_26_12).map(ReportInterval.QUARTERLY::offeredOn),
        )
        assertEquals(true, ReportInterval.MONTHLY.offeredOn(ActualRelease.ACTUAL_26_11))
    }

    @Test
    fun paymentsAreGrossWithTransfersAndUncategorizedRows() {
        val result = run(report())
        assertEquals("2026-06-01" to "2026-12-31", result.from to result.to)
        assertEquals(
            listOf(
                "rent" to -225_000L,
                "TRANSFERS" to -65_000L,
                "food" to -23_000L,
                "games" to -7_500L,
                "UNCATEGORIZED" to -7_000L,
                "gifts" to -6_000L,
            ),
            result.figures(),
        )
        assertEquals(-333_500, result.totalMinor)
        assertEquals(13, result.count)
        assertEquals(listOf(0L, 0, 0, -800, -200_000, -72_000, -60_700), result.intervalTotals)
    }

    @Test
    fun depositsCountStartingBalancesAndRefunds() {
        val result = run(report(ReportBalance.DEPOSIT))
        assertEquals(
            listOf("starting" to 500_000L, "salary" to 300_000L, "TRANSFERS" to 50_000L, "UNCATEGORIZED" to 4_000L, "food" to 3_500L),
            result.figures(),
        )
        assertEquals(857_500, result.totalMinor)
    }

    @Test
    fun netFiguresMatchActual() {
        val net = run(report(ReportBalance.NET))
        assertEquals(524_000, net.totalMinor)
        assertEquals(
            listOf("starting", "salary", "UNCATEGORIZED", "gifts", "games", "TRANSFERS", "food", "rent"),
            net.figures().map { it.first },
        )
        assertEquals(-258_700, run(report(ReportBalance.NET_PAYMENT)).totalMinor)
        assertEquals(listOf("rent" to -225_000L, "food" to -19_500L), run(report(ReportBalance.NET_PAYMENT)).figures().take(2))
        val deposit = run(report(ReportBalance.NET_DEPOSIT))
        assertEquals(782_700, deposit.totalMinor)
        assertEquals(listOf("starting" to 500_000L, "salary" to 300_000L), deposit.figures())
    }

    @Test
    fun showOptionsDropRowsAsActualDoes() {
        val offBudget = run(report(ReportBalance.NET, options = ReportOptions(showOffBudget = true)))
        assertEquals("OFF_BUDGET" to 937_000L, offBudget.figures().first())
        assertEquals(1_461_000, offBudget.totalMinor)
        val noHidden = run(report(options = ReportOptions(showHiddenCategories = false)))
        assertEquals(listOf("rent", "TRANSFERS", "food", "UNCATEGORIZED"), noHidden.figures().map { it.first })
        assertEquals(-320_000, noHidden.totalMinor)
        val noUncategorized = run(report(ReportBalance.NET, options = ReportOptions(showOffBudget = true, showUncategorized = false)))
        assertEquals(1_479_000, noUncategorized.totalMinor)
        assertEquals(7, noUncategorized.rows.size)
    }

    @Test
    fun groupsPayeesAndAccounts() {
        val options = ReportOptions(showOffBudget = true)
        assertEquals(
            listOf("UNCATEGORIZED_AND_OFF_BUDGET" to 919_000L, "income" to 800_000L, "fun" to -7_500L, "bills" to -250_500L),
            run(report(ReportBalance.NET, ReportGrouping.GROUP, options = options)).figures(),
        )
        val payees = run(report(grouping = ReportGrouping.PAYEE))
        assertEquals(
            listOf(
                "landlord" to -200_000L,
                "to-savings" to -50_000L,
                "to-brokerage" to -40_000L,
                "market" to -23_500L,
                "cafe" to -7_000L,
                "friend" to -6_000L,
            ),
            payees.figures(),
        )
        assertEquals(-326_500, payees.totalMinor)
        assertEquals(
            listOf("brokerage" to 937_000L, "checking" to 486_500L, "savings" to 50_000L, "card" to -12_500L),
            run(report(ReportBalance.NET, ReportGrouping.ACCOUNT, options = options)).figures(),
        )
    }

    @Test
    fun periodsFollowActualsLiveRanges() {
        val excluded = run(report(range = ReportRange.LAST_3_MONTHS, options = ReportOptions(includeCurrentInterval = false)))
        assertEquals("2026-09-01" to "2026-11-30", excluded.from to excluded.to)
        assertEquals(-272_800, excluded.totalMinor)
        val ytd = run(report(range = ReportRange.YEAR_TO_DATE).copy(interval = ReportInterval.MONTHLY))
        assertEquals("2026-05-20" to today, ytd.from to ytd.to)
        assertEquals(-334_499, ytd.totalMinor)
        assertEquals(listOf(-999L, 0, 0, 0, -800, -200_000, -72_000, -60_700), ytd.intervalTotals)
        assertEquals(listOf(-999L, 0, 0, 0, -800, 0, -15_000, -7_200), ytd.rows.first { it.key == "food" }.intervals)
        assertEquals(-60_700, run(report(range = ReportRange.THIS_MONTH)).totalMinor)
        val quarterly = run(report(ReportBalance.NET_DEPOSIT, range = ReportRange.LAST_12_MONTHS).copy(interval = ReportInterval.QUARTERLY))
        assertEquals(523_001, quarterly.totalMinor)
        assertEquals(listOf(0L, 0, 499_001, 700, 23_300), quarterly.intervalTotals)
    }

    @Test
    fun emptyRowsFollowTheServerRelease() {
        val empty = report(range = ReportRange.LAST_MONTH, options = ReportOptions(false, showEmpty = true, showHiddenCategories = false))
        assertEquals(
            listOf("TRANSFERS", "food", "UNCATEGORIZED", "rent", "salary", "starting"),
            run(empty).figures().map { it.first },
        )
        assertEquals(
            listOf("TRANSFERS", "food", "UNCATEGORIZED", "rent", "gifts", "games", "salary", "starting", "OFF_BUDGET"),
            run(empty, ActualRelease.ACTUAL_26_11).figures().map { it.first },
        )
        val groups =
            report(grouping = ReportGrouping.GROUP, range = ReportRange.LAST_MONTH, options = empty.options.copy(showUncategorized = false))
        assertEquals(listOf("bills" to -15_000L, "income" to 0L), run(groups).figures())
        assertEquals(
            listOf("bills", "fun", "income", "UNCATEGORIZED_AND_OFF_BUDGET"),
            run(groups, ActualRelease.ACTUAL_26_11).figures().map { it.first },
        )
        val food = report(options = ReportOptions(showEmpty = true, showOffBudget = true)).copy(categoryIds = listOf("food"))
        assertEquals(listOf("food" to -23_000L, "OFF_BUDGET" to -3_000L), run(food).figures())
        assertEquals(9, run(food, ActualRelease.ACTUAL_26_11).rows.size)
        assertEquals(-26_000, run(food).totalMinor)
    }

    @Test
    fun filtersByAccountAndPayeeAndNamesMissingRates() {
        val rows = REPORT_TRANSACTIONS + reportRow("yen", "2026-12-08", "card", "food", "cafe", -1_000)
        val book = reportBook(rows, mapOf("card" to "JPY"))
        val filtered =
            CustomReports.run(
                report().copy(accountIds = listOf("card"), payeeIds = listOf("cafe")),
                rows,
                book,
                usd,
                today,
                ActualRelease.ACTUAL_26_12,
            )
        assertEquals(emptyList(), filtered.rows)
        assertEquals(mapOf("JPY" to -6_500L), filtered.unconverted)
        val rated = CountingCurrency("USD", listOf(ExchangeRate("JPY", "USD", "0.5", "2026-01-01")))
        val converted = CustomReports.run(report().copy(payeeIds = listOf("cafe")), rows, book, rated, today, ActualRelease.ACTUAL_26_12)
        assertEquals(listOf("food" to -4_000L), converted.figures())
    }

    @Test
    fun keepsReportsAsJson() {
        val report =
            CustomReport(
                "r1",
                "Trips",
                ReportRange.CUSTOM,
                ReportGrouping.GROUP,
                ReportBalance.NET_DEPOSIT,
                "2026-01-01",
                "2026-03-31",
                listOf("a"),
                listOf("c"),
                listOf("p"),
                ReportInterval.YEARLY,
                ReportOptions(false, true, true, false, false),
            )
        assertEquals(report, CustomReport.fromJson("r1", report.toJson()))
        val odd =
            Json
                .parseToJsonElement(
                    """{"range":"NOPE","grouping":"NOPE","balanceType":"NOPE","interval":"NOPE","accountIds":[1,{}],"showEmpty":"x"}""",
                ).jsonObject
        assertEquals(CustomReport("r2", "", accountIds = listOf("1")), CustomReport.fromJson("r2", odd))
        val unpaired = CustomReport("r3", "", ReportRange.THIS_MONTH, interval = ReportInterval.YEARLY)
        assertEquals(unpaired.copy(range = ReportRange.YEAR_TO_DATE), CustomReport.fromJson("r3", unpaired.toJson()))
    }
}
