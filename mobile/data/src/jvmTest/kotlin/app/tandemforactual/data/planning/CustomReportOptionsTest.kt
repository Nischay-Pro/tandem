package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import kotlin.test.Test
import kotlin.test.assertEquals

/** Reports over [OPTION_TRANSACTIONS] on 2026-12-17 with weeks from Monday, each figure as Actual's own code gives it. */
class CustomReportOptionsTest {
    private val extras = ReportExtras(OPTION_TAGS, ReportBudgets.of(OPTION_MONTHS), 1)
    private val names =
        mapOf(
            "food" to "Food",
            "rent" to "Rent",
            "gifts" to "Gifts",
            "games" to "Games",
            "salary" to "Salary",
            "starting" to "Starting Balances",
            "misc" to "Misc",
            "travel" to "travel",
            "bills" to "Bills",
            "fun" to "Fun",
            "income" to "Income",
            "extra" to "Extra",
            "market" to "Market",
            "cafe" to "Cafe",
            "landlord" to "Landlord",
            "employer" to "Employer",
            "friend" to "Friend",
            "opening" to "Starting Balance",
            "to-savings" to "Savings",
            "to-checking" to "Checking",
            "to-brokerage" to "Brokerage",
        )
    private val accounts = mapOf("checking" to "Checking", "card" to "Card", "savings" to "Savings", "brokerage" to "Brokerage")

    private fun name(
        report: CustomReport,
        row: ReportRow,
    ): String =
        when {
            row.special == ReportSpecialRow.UNCATEGORIZED -> "Uncategorized"
            row.special == ReportSpecialRow.TRANSFERS -> "Transfers"
            row.special == ReportSpecialRow.OFF_BUDGET -> "Off budget"
            row.special == ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET -> "Uncategorized & Off budget"
            row.special == ReportSpecialRow.UNTAGGED -> "Untagged"
            report.grouping == ReportGrouping.TAG -> row.tags.joinToString(" + ") { "#$it" }
            report.grouping == ReportGrouping.ACCOUNT -> accounts.getValue(row.key.orEmpty())
            else -> names.getValue(row.key.orEmpty())
        }

    private fun key(row: ReportRow): String =
        when (row.special) {
            null, ReportSpecialRow.UNTAGGED -> row.key.orEmpty()
            ReportSpecialRow.UNCATEGORIZED -> "other"
            ReportSpecialRow.TRANSFERS -> "transfer"
            ReportSpecialRow.OFF_BUDGET -> "off_budget"
            ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET -> "all"
        }

    private fun sparse(values: List<Long>) = values.withIndex().filter { it.value != 0L }.map { "${it.index}=${it.value}" }

    private fun check(
        title: String,
        report: CustomReport,
        expected: List<String>,
        release: ActualRelease,
    ) {
        val result =
            CustomReports
                .run(report, OPTION_TRANSACTIONS, optionBook(), CountingCurrency("USD", emptyList()), "2026-12-17", release, extras)
                .sortedForReport(report) { name(report, it) }
        val timed = report.interval != ReportInterval.NONE
        val intervals = if (timed) result.intervalTotals else result.months.map { it.second }
        val rows =
            result.rows.map { row ->
                if (report.grouping == ReportGrouping.INTERVAL) {
                    "${row.totalMinor}"
                } else {
                    (listOf(key(row), "${row.totalMinor}") + if (timed) sparse(row.intervals) else emptyList()).joinToString(" ")
                }
            }
        val actual =
            listOf("${result.from}..${result.to} ${result.totalMinor}") + rows +
                (listOf("${intervals.size} intervals") + sparse(intervals)).joinToString(" ")
        assertEquals(expected, actual, title)
    }

    @Test
    fun periodsMatchActualsLiveRanges() {
        check(
            "range THIS_WEEK",
            CustomReport("r", "R", ReportRange.THIS_WEEK, ReportGrouping.CATEGORY, ReportBalance.PAYMENT, interval = ReportInterval.DAILY),
            listOf(
                "2026-12-14..2026-12-20 -2500",
                "misc -2500 0=-2500",
                "7 intervals 0=-2500",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range LAST_WEEK",
            CustomReport("r", "R", ReportRange.LAST_WEEK, ReportGrouping.CATEGORY, ReportBalance.PAYMENT, interval = ReportInterval.WEEKLY),
            listOf(
                "2026-12-07..2026-12-20 -14000",
                "food -6000 0=-6000",
                "games -3000 0=-3000",
                "misc -2500 1=-2500",
                "travel -2500 0=-2500",
                "2 intervals 0=-11500 1=-2500",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range THIS_MONTH",
            CustomReport("r", "R", ReportRange.THIS_MONTH, ReportGrouping.CATEGORY, ReportBalance.PAYMENT, interval = ReportInterval.DAILY),
            listOf(
                "2026-12-01..2026-12-31 -65700",
                "rent -25000 0=-25000",
                "transfer -15000 1=-15000",
                "games -7500 4=-4500 6=-3000",
                "food -7200 6=-6000 24=-1200",
                "gifts -6000 3=-6000",
                "misc -2500 13=-2500",
                "travel -2500 12=-2500",
                "31 intervals 0=-25000 1=-15000 3=-6000 4=-4500 6=-9000 12=-2500 13=-2500 24=-1200",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range LAST_MONTH",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_MONTH,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.WEEKLY,
            ),
            listOf(
                "2026-11-01..2026-12-31 -145000",
                "transfer -65000 1=-50000 5=-15000",
                "rent -32300 5=-32300",
                "food -22200 1=-15000 6=-6000 8=-1200",
                "games -7500 5=-4500 6=-3000",
                "other -7000 1=-7000",
                "gifts -6000 5=-6000",
                "misc -2500 7=-2500",
                "travel -2500 6=-2500",
                "10 intervals 1=-72000 5=-57800 6=-11500 7=-2500 8=-1200",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range CURRENT_QUARTER",
            CustomReport(
                "r",
                "R",
                ReportRange.CURRENT_QUARTER,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.QUARTERLY,
            ),
            listOf(
                "2026-10-01..2026-12-31 -345000",
                "rent -232300 0=-232300",
                "transfer -65000 0=-65000",
                "food -22200 0=-22200",
                "games -7500 0=-7500",
                "other -7000 0=-7000",
                "gifts -6000 0=-6000",
                "misc -2500 0=-2500",
                "travel -2500 0=-2500",
                "1 intervals 0=-345000",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range PREVIOUS_QUARTER",
            CustomReport(
                "r",
                "R",
                ReportRange.PREVIOUS_QUARTER,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.MONTHLY,
            ),
            listOf(
                "2026-07-01..2026-09-30 -800",
                "food -800 2=-800",
                "3 intervals 2=-800",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range LAST_30_DAYS",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_30_DAYS,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.DAILY,
            ),
            listOf(
                "2026-11-18..2026-12-17 -71800",
                "rent -32300 12=-7300 13=-25000",
                "transfer -15000 14=-15000",
                "games -7500 17=-4500 19=-3000",
                "gifts -6000 16=-6000",
                "food -6000 19=-6000",
                "misc -2500 26=-2500",
                "travel -2500 25=-2500",
                "30 intervals 12=-7300 13=-25000 14=-15000 16=-6000 17=-4500 19=-9000 25=-2500 26=-2500",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range LAST_3_MONTHS",
            CustomReport("r", "R", ReportRange.LAST_3_MONTHS, ReportGrouping.CATEGORY, ReportBalance.PAYMENT),
            listOf(
                "2026-09-01..2026-12-31 -345800",
                "rent -232300",
                "transfer -65000",
                "food -23000",
                "games -7500",
                "other -7000",
                "gifts -6000",
                "misc -2500",
                "travel -2500",
                "4 intervals 0=-800 1=-200000 2=-79300 3=-65700",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range LAST_6_MONTHS",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_6_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.QUARTERLY,
            ),
            listOf(
                "2026-06-01..2026-12-31 -345800",
                "rent -232300 2=-232300",
                "transfer -65000 2=-65000",
                "food -23000 1=-800 2=-22200",
                "games -7500 2=-7500",
                "other -7000 2=-7000",
                "gifts -6000 2=-6000",
                "misc -2500 2=-2500",
                "travel -2500 2=-2500",
                "3 intervals 1=-800 2=-345000",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range LAST_12_MONTHS",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_12_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.MONTHLY,
            ),
            listOf(
                "2025-12-01..2026-12-31 -350899",
                "rent -232300 10=-200000 11=-7300 12=-25000",
                "transfer -65000 11=-50000 12=-15000",
                "food -28099 0=-4100 5=-999 9=-800 11=-15000 12=-7200",
                "games -7500 12=-7500",
                "other -7000 11=-7000",
                "gifts -6000 12=-6000",
                "misc -2500 12=-2500",
                "travel -2500 12=-2500",
                "13 intervals 0=-4100 5=-999 9=-800 10=-200000 11=-79300 12=-65700",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range YEAR_TO_DATE",
            CustomReport(
                "r",
                "R",
                ReportRange.YEAR_TO_DATE,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.WEEKLY,
            ),
            listOf(
                "2026-01-01..2026-12-17 -345599",
                "rent -232300 41=-200000 48=-32300",
                "transfer -65000 44=-50000 48=-15000",
                "food -22799 20=-999 36=-800 44=-15000 49=-6000",
                "games -7500 48=-4500 49=-3000",
                "other -7000 44=-7000",
                "gifts -6000 48=-6000",
                "misc -2500 50=-2500",
                "travel -2500 49=-2500",
                "51 intervals 20=-999 36=-800 41=-200000 44=-72000 48=-57800 49=-11500 50=-2500",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range LAST_YEAR",
            CustomReport("r", "R", ReportRange.LAST_YEAR, ReportGrouping.CATEGORY, ReportBalance.PAYMENT, interval = ReportInterval.YEARLY),
            listOf(
                "2025-12-16..2025-12-31 -4100",
                "food -4100 0=-4100",
                "1 intervals 0=-4100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range PRIOR_YEAR_TO_DATE",
            CustomReport(
                "r",
                "R",
                ReportRange.PRIOR_YEAR_TO_DATE,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.MONTHLY,
            ),
            listOf(
                "2025-12-16..2025-12-17 -4100",
                "food -4100 0=-4100",
                "1 intervals 0=-4100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "range ALL_TIME",
            CustomReport("r", "R", ReportRange.ALL_TIME, ReportGrouping.CATEGORY, ReportBalance.PAYMENT, interval = ReportInterval.YEARLY),
            listOf(
                "2025-12-16..2027-01-03 -351999",
                "rent -232300 1=-232300",
                "transfer -65000 1=-65000",
                "food -29199 0=-4100 1=-23999 2=-1100",
                "games -7500 1=-7500",
                "other -7000 1=-7000",
                "gifts -6000 1=-6000",
                "misc -2500 1=-2500",
                "travel -2500 1=-2500",
                "3 intervals 0=-4100 1=-346799 2=-1100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "last week without this week",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_WEEK,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.DAILY,
                options = ReportOptions(includeCurrentInterval = false),
            ),
            listOf(
                "2026-12-07..2026-12-13 -11500",
                "food -6000 0=-6000",
                "games -3000 0=-3000",
                "travel -2500 6=-2500",
                "7 intervals 0=-9000 6=-2500",
            ),
            ActualRelease.ACTUAL_26_12,
        )
    }

    @Test
    fun customDatesSnapToEachInterval() {
        check(
            "custom DAILY",
            CustomReport(
                "r",
                "R",
                ReportRange.CUSTOM,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                startDate = "2026-11-28",
                endDate = "2026-12-09",
                interval = ReportInterval.DAILY,
            ),
            listOf(
                "2026-11-28..2026-12-09 -64300",
                "misc 2500 10=2500",
                "gifts -6000 6=-6000",
                "food -6000 9=-6000",
                "games -7500 7=-4500 9=-3000",
                "transfer -15000 4=-15000",
                "rent -32300 2=-7300 3=-25000",
                "12 intervals 2=-7300 3=-25000 4=-15000 6=-6000 7=-4500 9=-9000 10=2500",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "custom WEEKLY",
            CustomReport(
                "r",
                "R",
                ReportRange.CUSTOM,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                startDate = "2026-11-02",
                endDate = "2026-12-13",
                interval = ReportInterval.WEEKLY,
            ),
            listOf(
                "2026-11-02..2026-12-13 -84800",
                "misc 2500 5=2500",
                "travel -2500 5=-2500",
                "other -3000 0=-3000",
                "gifts -6000 4=-6000",
                "games -7500 4=-4500 5=-3000",
                "transfer -15000 4=-15000",
                "food -21000 0=-15000 5=-6000",
                "rent -32300 4=-32300",
                "6 intervals 0=-18000 4=-57800 5=-9000",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "custom MONTHLY",
            CustomReport(
                "r",
                "R",
                ReportRange.CUSTOM,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                startDate = "2026-09-01",
                endDate = "2026-11-30",
                interval = ReportInterval.MONTHLY,
            ),
            listOf(
                "2026-09-01..2026-11-30 77400",
                "salary 300000 2=300000",
                "transfer 0",
                "other -3000 2=-3000",
                "food -12300 0=700 1=2000 2=-15000",
                "rent -207300 1=-200000 2=-7300",
                "3 intervals 0=700 1=-198000 2=274700",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "custom NONE",
            CustomReport(
                "r",
                "R",
                ReportRange.CUSTOM,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                startDate = "2026-09-01",
                endDate = "2026-11-30",
            ),
            listOf(
                "2026-09-01..2026-11-30 77400",
                "salary 300000",
                "transfer 0",
                "other -3000",
                "food -12300",
                "rent -207300",
                "3 intervals 0=700 1=-198000 2=274700",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "custom QUARTERLY",
            CustomReport(
                "r",
                "R",
                ReportRange.CUSTOM,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                startDate = "2026-07-01",
                endDate = "2026-12-31",
                interval = ReportInterval.QUARTERLY,
            ),
            listOf(
                "2026-07-01..2026-12-31 14200",
                "salary 300000 1=300000",
                "misc 0",
                "travel -2500 1=-2500",
                "other -3000 1=-3000",
                "gifts -6000 1=-6000",
                "games -7500 1=-7500",
                "transfer -15000 1=-15000",
                "food -19500 0=700 1=-20200",
                "rent -232300 1=-232300",
                "2 intervals 0=700 1=13500",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "custom YEARLY",
            CustomReport(
                "r",
                "R",
                ReportRange.CUSTOM,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                startDate = "2025-01-01",
                endDate = "2026-12-31",
                interval = ReportInterval.YEARLY,
            ),
            listOf(
                "2025-01-01..2026-12-31 599101",
                "starting 500000 1=500000",
                "salary 390000 0=90000 1=300000",
                "misc 0",
                "travel -2500 1=-2500",
                "other -3000 1=-3000",
                "gifts -6000 1=-6000",
                "games -7500 1=-7500",
                "transfer -15000 1=-15000",
                "food -24599 0=-4100 1=-20499",
                "rent -232300 1=-232300",
                "2 intervals 0=85900 1=513201",
            ),
            ActualRelease.ACTUAL_26_12,
        )
    }

    @Test
    fun groupsByTagAndInterval() {
        check(
            "tags",
            CustomReport("r", "R", ReportRange.ALL_TIME, ReportGrouping.TAG, ReportBalance.NET),
            listOf(
                "2025-12-16..2027-01-03 598001",
                "tag-group:untagged 325701",
                "tag-group:t1:t2 298800",
                "tag-group:t4 -4500",
                "tag-group:t2 -8500",
                "tag-group:t1 -13500",
                "14 intervals 0=85900 5=-999 6=500000 9=700 10=-198000 11=274700 12=-63200 13=-1100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "tags with empty ones",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_6_MONTHS,
                ReportGrouping.TAG,
                ReportBalance.PAYMENT,
                interval = ReportInterval.MONTHLY,
                options = ReportOptions(showEmpty = true),
            ),
            listOf(
                "2026-06-01..2026-12-31 -345800",
                "tag-group:untagged -316600 3=-800 4=-200000 5=-64300 6=-51500",
                "tag-group:t1 -13500 5=-5000 6=-8500",
                "tag-group:t2 -10000 5=-10000",
                "tag-group:t4 -4500 6=-4500",
                "tag-group:t1:t2 -1200 6=-1200",
                "tag-group:t3 0",
                "7 intervals 3=-800 4=-200000 5=-79300 6=-65700",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "chosen tags",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.TAG,
                ReportBalance.PAYMENT,
                tagIds = listOf("t2", "t1", "t5"),
                interval = ReportInterval.QUARTERLY,
                options = ReportOptions(showEmpty = true),
            ),
            listOf(
                "2025-12-16..2027-01-03 -351999",
                "tag-group:untagged -327299 0=-4100 2=-999 3=-800 4=-320300 5=-1100",
                "tag-group:t1 -13500 4=-13500",
                "tag-group:t2 -10000 4=-10000",
                "tag-group:t1:t2 -1200 4=-1200",
                "6 intervals 0=-4100 2=-999 3=-800 4=-345000 5=-1100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "interval rows",
            CustomReport("r", "R", ReportRange.LAST_6_MONTHS, ReportGrouping.INTERVAL, ReportBalance.NET),
            listOf(
                "2026-06-01..2026-12-31 514200",
                "500000",
                "0",
                "0",
                "700",
                "-198000",
                "274700",
                "-63200",
                "7 intervals 0=500000 3=700 4=-198000 5=274700 6=-63200",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "weekly interval rows",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_30_DAYS,
                ReportGrouping.INTERVAL,
                ReportBalance.NET_DEPOSIT,
                interval = ReportInterval.WEEKLY,
                options = ReportOptions(trimIntervals = true),
            ),
            listOf(
                "2026-11-18..2026-12-17 0",
                "0 intervals",
            ),
            ActualRelease.ACTUAL_26_12,
        )
    }

    @Test
    fun groupsAccountsGroupsAndPayees() {
        check(
            "groups off budget",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.GROUP,
                ReportBalance.NET,
                interval = ReportInterval.YEARLY,
                options = ReportOptions(showOffBudget = true),
            ),
            listOf(
                "2025-12-16..2027-01-03 1535001",
                "all 919000 1=919000",
                "income 890000 0=90000 1=800000",
                "extra -2500 1=-2500",
                "fun -7500 1=-7500",
                "bills -263999 0=-4100 1=-258799 2=-1100",
                "3 intervals 0=85900 1=1450201 2=-1100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "accounts",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_12_MONTHS,
                ReportGrouping.ACCOUNT,
                ReportBalance.NET,
                interval = ReportInterval.QUARTERLY,
                options = ReportOptions(showOffBudget = true, showEmpty = true),
            ),
            listOf(
                "2025-12-01..2026-12-31 1536101",
                "brokerage 937000 2=900000 4=37000",
                "checking 571401 0=85900 2=499001 4=-13500",
                "savings 50000 4=50000",
                "card -22300 3=700 4=-23000",
                "5 intervals 0=85900 2=1399001 3=700 4=50500",
            ),
            ActualRelease.ACTUAL_26_12,
        )
    }

    @Test
    fun sortsAsActualDoes() {
        check(
            "payees by name",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.PAYEE,
                ReportBalance.PAYMENT,
                options = ReportOptions(showEmpty = true),
                sortBy = ReportSort.NAME,
            ),
            listOf(
                "2025-12-16..2027-01-03 -344999",
                "to-brokerage -40000",
                "cafe -9500",
                "to-checking 0",
                "employer 0",
                "friend -6000",
                "landlord -207300",
                "market -32199",
                "to-savings -50000",
                "opening 0",
                "14 intervals 0=-4100 5=-999 9=-800 10=-200000 11=-72300 12=-65700 13=-1100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "categories by name",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                options = ReportOptions(showEmpty = true),
                sortBy = ReportSort.NAME,
            ),
            listOf(
                "2025-12-16..2027-01-03 598001",
                "food -25699",
                "games -7500",
                "gifts -6000",
                "misc 0",
                "rent -232300",
                "salary 390000",
                "starting 500000",
                "transfer -15000",
                "travel -2500",
                "other -3000",
                "14 intervals 0=85900 5=-999 6=500000 9=700 10=-198000 11=274700 12=-63200 13=-1100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "budget order",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                options = ReportOptions(showEmpty = true),
                sortBy = ReportSort.BUDGET,
            ),
            listOf(
                "2025-12-16..2027-01-03 598001",
                "games -7500",
                "misc 0",
                "travel -2500",
                "rent -232300",
                "gifts -6000",
                "food -25699",
                "salary 390000",
                "starting 500000",
                "other -3000",
                "transfer -15000",
                "14 intervals 0=85900 5=-999 6=500000 9=700 10=-198000 11=274700 12=-63200 13=-1100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "budget order groups",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.GROUP,
                ReportBalance.NET,
                options = ReportOptions(showEmpty = true),
                sortBy = ReportSort.BUDGET,
            ),
            listOf(
                "2025-12-16..2027-01-03 598001",
                "fun -7500",
                "extra -2500",
                "bills -263999",
                "income 890000",
                "all -18000",
                "14 intervals 0=85900 5=-999 6=500000 9=700 10=-198000 11=274700 12=-63200 13=-1100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "ascending",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_6_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                interval = ReportInterval.MONTHLY,
                sortBy = ReportSort.ASCENDING,
            ),
            listOf(
                "2026-06-01..2026-12-31 514200",
                "rent -232300 4=-200000 5=-7300 6=-25000",
                "food -19500 3=700 4=2000 5=-15000 6=-7200",
                "transfer -15000 6=-15000",
                "games -7500 6=-7500",
                "gifts -6000 6=-6000",
                "other -3000 5=-3000",
                "travel -2500 6=-2500",
                "misc 0",
                "salary 300000 5=300000",
                "starting 500000 0=500000",
                "7 intervals 0=500000 3=700 4=-198000 5=274700 6=-63200",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "ascending payments",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_6_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.MONTHLY,
                sortBy = ReportSort.ASCENDING,
            ),
            listOf(
                "2026-06-01..2026-12-31 -345800",
                "misc -2500 6=-2500",
                "travel -2500 6=-2500",
                "gifts -6000 6=-6000",
                "other -7000 5=-7000",
                "games -7500 6=-7500",
                "food -23000 3=-800 5=-15000 6=-7200",
                "transfer -65000 5=-50000 6=-15000",
                "rent -232300 4=-200000 5=-7300 6=-25000",
                "7 intervals 3=-800 4=-200000 5=-79300 6=-65700",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "net payment descending",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_12_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.NET_PAYMENT,
                interval = ReportInterval.MONTHLY,
            ),
            listOf(
                "2025-12-01..2026-12-31 -262199",
                "rent -232300 10=-200000 11=-7300 12=-25000",
                "food -24599 0=-4100 5=-999 11=-15000 12=-7200",
                "transfer -15000 12=-15000",
                "games -7500 12=-7500",
                "gifts -6000 12=-6000",
                "other -3000 11=-3000",
                "travel -2500 12=-2500",
                "13 intervals 5=-999 10=-198000 12=-63200",
            ),
            ActualRelease.ACTUAL_26_12,
        )
    }

    @Test
    fun trimsEmptyIntervalsAtEitherEnd() {
        check(
            "trimmed",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_12_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                interval = ReportInterval.MONTHLY,
                options = ReportOptions(trimIntervals = true),
            ),
            listOf(
                "2025-12-01..2026-12-31 -350899",
                "rent -232300 10=-200000 11=-7300 12=-25000",
                "transfer -65000 11=-50000 12=-15000",
                "food -28099 0=-4100 5=-999 9=-800 11=-15000 12=-7200",
                "games -7500 12=-7500",
                "other -7000 11=-7000",
                "gifts -6000 12=-6000",
                "misc -2500 12=-2500",
                "travel -2500 12=-2500",
                "13 intervals 0=-4100 5=-999 9=-800 10=-200000 11=-79300 12=-65700",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "trimmed with empty rows",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.CATEGORY,
                ReportBalance.DEPOSIT,
                interval = ReportInterval.WEEKLY,
                options = ReportOptions(trimIntervals = true, showEmpty = true),
            ),
            listOf(
                "2025-12-16..2027-01-03 950000",
                "starting 500000 24=500000",
                "salary 390000 0=90000 45=300000",
                "transfer 50000 46=50000",
                "other 4000 46=4000",
                "food 3500 38=1500 44=2000",
                "misc 2500 51=2500",
                "games 0",
                "travel 0",
                "rent 0",
                "gifts 0",
                "52 intervals 0=90000 24=500000 38=1500 44=2000 45=300000 46=54000 51=2500",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "trimmed to nothing",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_WEEK,
                ReportGrouping.TAG,
                ReportBalance.PAYMENT,
                categoryIds = listOf("gifts"),
                interval = ReportInterval.DAILY,
                options = ReportOptions(trimIntervals = true),
            ),
            listOf(
                "2026-12-07..2026-12-20 0",
                "0 intervals",
            ),
            ActualRelease.ACTUAL_26_12,
        )
    }

    @Test
    fun matchesAnyOrAllFilters() {
        check(
            "any filter",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.CATEGORY,
                ReportBalance.NET,
                categoryIds = listOf("food"),
                payeeIds = listOf("cafe", "friend"),
                interval = ReportInterval.MONTHLY,
                matchAny = true,
            ),
            listOf(
                "2025-12-16..2027-01-03 -27699",
                "other 4000 11=4000",
                "misc 0",
                "gifts -6000 12=-6000",
                "food -25699 0=-4100 5=-999 9=700 10=2000 11=-15000 12=-7200 13=-1100",
                "14 intervals 0=-4100 5=-999 9=700 10=2000 11=-11000 12=-13200 13=-1100",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "any filter nothing",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_WEEK,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                accountIds = listOf("brokerage"),
                categoryIds = listOf("gifts"),
                interval = ReportInterval.DAILY,
                matchAny = true,
            ),
            listOf(
                "2026-12-07..2026-12-20 0",
                "14 intervals",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "all filters",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.CATEGORY,
                ReportBalance.PAYMENT,
                accountIds = listOf("card"),
                categoryIds = listOf("food", "misc"),
            ),
            listOf(
                "2025-12-16..2027-01-03 -9500",
                "food -7000",
                "misc -2500",
                "14 intervals 9=-800 11=-5000 12=-3700",
            ),
            ActualRelease.ACTUAL_26_12,
        )
    }

    @Test
    fun budgetedReadsTheBudgetsMonths() {
        check(
            "budgeted",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_6_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.BUDGETED,
                interval = ReportInterval.MONTHLY,
            ),
            listOf(
                "2026-06-01..2026-12-31 826300",
                "rent 600000 1=200000 3=200000 5=200000",
                "food 146300 0=20600 1=20700 2=20800 3=20900 4=21000 5=21100 6=21200",
                "gifts 35000 0=5000 1=5000 2=5000 3=5000 4=5000 5=5000 6=5000",
                "travel 17500 0=2500 1=2500 2=2500 3=2500 4=2500 5=2500 6=2500",
                "games 17000 0=3000 1=3000 2=3000 3=3000 4=3000 5=-1000 6=3000",
                "misc 10500 0=1500 1=1500 2=1500 3=1500 4=1500 5=1500 6=1500",
                "7 intervals 0=32600 1=232700 2=32800 3=232900 4=33000 5=229100 6=33200",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "budgeted groups",
            CustomReport(
                "r",
                "R",
                ReportRange.ALL_TIME,
                ReportGrouping.GROUP,
                ReportBalance.BUDGETED,
                interval = ReportInterval.YEARLY,
                options = ReportOptions(showEmpty = true),
            ),
            listOf(
                "2025-12-16..2027-01-03 1844100",
                "bills 1759100 0=26200 1=1507800 2=225100",
                "extra 47000 0=4000 1=40500 2=2500",
                "fun 38000 0=3000 1=32000 2=3000",
                "income 0",
                "all 0",
                "3 intervals 0=33200 1=1580300 2=230600",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "budgeted quarters",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_12_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.BUDGETED,
                categoryIds = listOf("food", "games", "salary"),
                interval = ReportInterval.QUARTERLY,
                options = ReportOptions(showHiddenCategories = false, trimIntervals = true),
            ),
            listOf(
                "2025-12-01..2026-12-31 269000",
                "food 269000 0=21200 1=60600 2=61500 3=62400 4=63300",
                "5 intervals 0=21200 1=60600 2=61500 3=62400 4=63300",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "budgeted interval rows",
            CustomReport("r", "R", ReportRange.YEAR_TO_DATE, ReportGrouping.INTERVAL, ReportBalance.BUDGETED),
            listOf(
                "2026-01-01..2026-12-17 1580300",
                "230600",
                "30700",
                "230800",
                "30900",
                "231000",
                "32600",
                "232700",
                "32800",
                "232900",
                "33000",
                "229100",
                "33200",
                "12 intervals 0=230600 1=30700 2=230800 3=30900 4=231000 5=32600 6=232700 7=32800 8=232900 9=33000 10=229100 11=33200",
            ),
            ActualRelease.ACTUAL_26_12,
        )
        check(
            "budgeted by name",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_3_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.BUDGETED,
                options = ReportOptions(showEmpty = true),
                sortBy = ReportSort.NAME,
            ),
            listOf(
                "2026-09-01..2026-12-31 528200",
                "food 84200",
                "games 8000",
                "gifts 20000",
                "misc 6000",
                "rent 400000",
                "salary 0",
                "starting 0",
                "transfer 0",
                "travel 10000",
                "other 0",
                "4 intervals 0=232900 1=33000 2=229100 3=33200",
            ),
            ActualRelease.ACTUAL_26_12,
        )
    }

    @Test
    fun followsTheServerRelease() {
        check(
            "empty rows on 26.11",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_MONTH,
                ReportGrouping.TAG,
                ReportBalance.PAYMENT,
                interval = ReportInterval.MONTHLY,
                options = ReportOptions(showEmpty = true, showHiddenCategories = false),
            ),
            listOf(
                "2026-11-01..2026-12-31 -131500",
                "tag-group:untagged -106800 0=-64300 1=-42500",
                "tag-group:t1 -13500 0=-5000 1=-8500",
                "tag-group:t2 -10000 0=-10000",
                "tag-group:t1:t2 -1200 1=-1200",
                "tag-group:t3 0",
                "tag-group:t4 0",
                "2 intervals 0=-79300 1=-52200",
            ),
            ActualRelease.ACTUAL_26_11,
        )
        check(
            "budgeted on 26.11",
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_YEAR,
                ReportGrouping.CATEGORY,
                ReportBalance.BUDGETED,
                interval = ReportInterval.YEARLY,
                options = ReportOptions(showEmpty = true),
            ),
            listOf(
                "2025-12-16..2025-12-31 33200",
                "food 21200 0=21200",
                "gifts 5000 0=5000",
                "games 3000 0=3000",
                "travel 2500 0=2500",
                "misc 1500 0=1500",
                "rent 0",
                "salary 0",
                "starting 0",
                "other 0",
                "off_budget 0",
                "transfer 0",
                "1 intervals 0=33200",
            ),
            ActualRelease.ACTUAL_26_11,
        )
    }

    @Test
    fun budgetedMovesTheReportToWhatActualOffersWithIt() {
        val daily =
            CustomReport(
                "r",
                "R",
                ReportRange.THIS_WEEK,
                ReportGrouping.PAYEE,
                accountIds = listOf("card"),
                categoryIds = listOf("food"),
                payeeIds = listOf("cafe"),
                interval = ReportInterval.DAILY,
            )
        val budgeted = daily.withBalance(ReportBalance.BUDGETED)
        assertEquals(
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_6_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.BUDGETED,
                categoryIds = listOf("food"),
                interval = ReportInterval.MONTHLY,
            ),
            budgeted,
        )
        val groups = CustomReport("r", "R", ReportRange.THIS_MONTH, ReportGrouping.GROUP, interval = ReportInterval.WEEKLY)
        assertEquals(
            ReportRange.THIS_MONTH to ReportGrouping.GROUP,
            groups.withBalance(ReportBalance.BUDGETED).let {
                it.range to
                    it.grouping
            },
        )
        assertEquals(daily.copy(balanceType = ReportBalance.NET), daily.withBalance(ReportBalance.NET))
        assertEquals(budgeted, CustomReport.fromJson("r", daily.copy(balanceType = ReportBalance.BUDGETED).toJson()))
        assertEquals(
            listOf(ReportGrouping.CATEGORY, ReportGrouping.GROUP, ReportGrouping.INTERVAL),
            ReportGrouping.entries.filter { ReportBalance.BUDGETED.offers(it) },
        )
        assertEquals(ReportGrouping.entries, ReportGrouping.entries.filter { ReportBalance.NET.offers(it) })
        assertEquals(
            listOf(ReportInterval.NONE, ReportInterval.MONTHLY, ReportInterval.QUARTERLY, ReportInterval.YEARLY),
            ReportInterval.entries.filter { ReportBalance.BUDGETED.offers(it) },
        )
        assertEquals(ReportInterval.entries, ReportInterval.entries.filter { ReportBalance.PAYMENT.offers(it) })
    }

    @Test
    fun keepsTheNewOptionsAsJson() {
        val report =
            CustomReport(
                "r",
                "Tags",
                ReportRange.ALL_TIME,
                ReportGrouping.TAG,
                ReportBalance.NET,
                categoryIds = listOf("food"),
                payeeIds = listOf("cafe"),
                interval = ReportInterval.WEEKLY,
                options = ReportOptions(trimIntervals = true),
                sortBy = ReportSort.NAME,
                tagIds = listOf("t1"),
                matchAny = true,
            )
        assertEquals(report, CustomReport.fromJson("r", report.toJson()))
        assertEquals(report.copy(matchAny = false), CustomReport.fromJson("r", report.copy(matchAny = false).toJson()))
        assertEquals(
            listOf(ReportRange.THIS_WEEK, ReportRange.LAST_WEEK, ReportRange.LAST_30_DAYS),
            ReportRange.entries.filter { it.shortPeriod },
        )
    }

    @Test
    fun namesSortOnlyRowsThatAreNotIntervals() {
        val rows = listOf(ReportRow("b", 1, 1), ReportRow("B", 2, 1), ReportRow("a", 3, 1))
        val result = CustomReportResult("x", "y", rows, emptyList(), 6, 3, emptyList(), emptyList(), emptyMap())
        val byName = CustomReport("r", "R", sortBy = ReportSort.NAME)
        assertEquals(listOf("a", "b", "B"), result.sortedForReport(byName) { it.key.orEmpty() }.rows.map { it.key })
        assertEquals(result, result.sortedForReport(byName.copy(grouping = ReportGrouping.INTERVAL)) { it.key.orEmpty() })
        assertEquals(result, result.sortedForReport(byName.copy(sortBy = ReportSort.BUDGET)) { it.key.orEmpty() })
    }
}
