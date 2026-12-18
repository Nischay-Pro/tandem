package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Groups with their categories under them, by category and by category and group, as Actual's own code gives them. */
class CustomReportGroupsTest {
    private val names =
        mapOf(
            "bills" to "Bills",
            "extra" to "Extra",
            "fun" to "Fun",
            "income" to "Income",
            "food" to "Food",
            "rent" to "Rent",
            "gifts" to "Gifts",
            "games" to "Games",
            "misc" to "Misc",
            "travel" to "travel",
            "salary" to "Salary",
            "starting" to "Starting Balances",
        )

    private fun name(row: ReportRow): String =
        when (row.special) {
            ReportSpecialRow.UNCATEGORIZED -> "Uncategorized"
            ReportSpecialRow.TRANSFERS -> "Transfers"
            ReportSpecialRow.OFF_BUDGET -> "Off budget"
            ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET -> "Uncategorized & Off budget"
            else -> names.getValue(row.key.orEmpty())
        }

    private fun line(row: ReportRow): String {
        val key =
            when (row.special) {
                ReportSpecialRow.UNCATEGORIZED -> "other"
                ReportSpecialRow.TRANSFERS -> "transfer"
                ReportSpecialRow.OFF_BUDGET -> "off_budget"
                ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET -> "all"
                else -> row.key.orEmpty()
            }
        val figures =
            row.intervals
                .withIndex()
                .filter { it.value != 0L }
                .map { "${it.index}=${it.value}" }
        return (listOf(key, "${row.totalMinor}") + figures).joinToString(" ")
    }

    private fun groups(
        report: CustomReport,
        release: ActualRelease = ActualRelease.ACTUAL_26_12,
    ): List<String> {
        val result =
            CustomReports
                .run(
                    report,
                    OPTION_TRANSACTIONS,
                    optionBook(),
                    CountingCurrency("USD", emptyList()),
                    "2026-12-17",
                    release,
                    ReportExtras(OPTION_TAGS, ReportBudgets.of(OPTION_MONTHS), 1),
                ).sortedForReport(report) { _, row -> name(row) }
        val groups = result.groups ?: return emptyList()
        return listOf("${groups.intervals.size} intervals") +
            groups.groups.map { group -> line(group.row) + " | " + group.categories.joinToString(" ; ", transform = ::line) }
    }

    @Test
    fun namesGroupsAndCategoriesInOrderWithActualsOwnGroup() {
        val report =
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_30_DAYS,
                ReportGrouping.CATEGORY_GROUP,
                ReportBalance.NET,
                interval = ReportInterval.DAILY,
                sortBy = ReportSort.NAME,
            )
        assertEquals(
            listOf(
                "30 intervals",
                "bills -44300 12=-7300 13=-25000 16=-6000 19=-6000 | food -6000 19=-6000 ; gifts -6000 16=-6000 ; rent -32300 12=-7300 13=-25000",
                "extra -2500 20=2500 25=-2500 26=-2500 | misc 0 20=2500 26=-2500 ; travel -2500 25=-2500",
                "fun -7500 17=-4500 19=-3000 | games -7500 17=-4500 19=-3000",
                "all -15000 14=-15000 | transfer -15000 14=-15000",
            ),
            groups(report),
        )
    }

    @Test
    fun trimsOverTheGroupsAndTheirCategories() {
        val report =
            CustomReport("r", "R", ReportRange.ALL_TIME, ReportGrouping.CATEGORY, options = ReportOptions(trimIntervals = true))
        assertEquals(
            listOf(
                "14 intervals",
                "bills -267499 0=-4100 5=-999 9=-800 10=-200000 11=-22300 12=-38200 13=-1100 | " +
                    "rent -232300 10=-200000 11=-7300 12=-25000 ; food -29199 0=-4100 5=-999 9=-800 11=-15000 12=-7200 13=-1100 ; " +
                    "gifts -6000 12=-6000",
                "all -72000 11=-57000 12=-15000 | transfer -65000 11=-50000 12=-15000 ; other -7000 11=-7000",
                "fun -7500 12=-7500 | games -7500 12=-7500",
                "extra -5000 12=-5000 | misc -2500 12=-2500 ; travel -2500 12=-2500",
            ),
            groups(report),
        )
    }

    @Test
    fun budgetedGroupsReadTheBudget() {
        val report = CustomReport("r", "R", ReportRange.LAST_6_MONTHS, ReportGrouping.CATEGORY, ReportBalance.BUDGETED)
        assertEquals(
            listOf(
                "7 intervals",
                "bills 781300 0=25600 1=225700 2=25800 3=225900 4=26000 5=226100 6=26200 | " +
                    "rent 600000 1=200000 3=200000 5=200000 ; food 146300 0=20600 1=20700 2=20800 3=20900 4=21000 5=21100 6=21200 ; " +
                    "gifts 35000 0=5000 1=5000 2=5000 3=5000 4=5000 5=5000 6=5000",
                "extra 28000 0=4000 1=4000 2=4000 3=4000 4=4000 5=4000 6=4000 | " +
                    "travel 17500 0=2500 1=2500 2=2500 3=2500 4=2500 5=2500 6=2500 ; misc 10500 0=1500 1=1500 2=1500 3=1500 4=1500 5=1500 6=1500",
                "fun 17000 0=3000 1=3000 2=3000 3=3000 4=3000 5=-1000 6=3000 | games 17000 0=3000 1=3000 2=3000 3=3000 4=3000 5=-1000 6=3000",
            ),
            groups(report),
        )
    }

    @Test
    fun actual2611ListsEveryCategoryOfEachGroup() {
        val report =
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_12_MONTHS,
                options = ReportOptions(showEmpty = true, showOffBudget = true, showHiddenCategories = false),
            )
        assertEquals(
            listOf(
                "13 intervals",
                "bills -260399 0=-4100 5=-999 9=-800 10=-200000 11=-22300 12=-32200 | " +
                    "rent -232300 10=-200000 11=-7300 12=-25000 ; food -28099 0=-4100 5=-999 9=-800 11=-15000 12=-7200 ; gifts 0",
                "all -75000 11=-57000 12=-18000 | transfer -65000 11=-50000 12=-15000 ; other -7000 11=-7000 ; off_budget -3000 12=-3000",
                "extra -5000 12=-5000 | misc -2500 12=-2500 ; travel -2500 12=-2500",
                "fun 0 | games 0",
                "income 0 | salary 0 ; starting 0",
            ),
            groups(report, ActualRelease.ACTUAL_26_11),
        )
    }

    @Test
    fun onlyCategoryReportsHaveGroups() {
        assertEquals(emptyList(), groups(CustomReport("r", "R", grouping = ReportGrouping.PAYEE)))
        val byInterval = CustomReport("r", "R", grouping = ReportGrouping.INTERVAL, sortBy = ReportSort.NAME)
        assertNull(
            CustomReportResult(
                "a",
                "b",
                emptyList(),
                0,
                0,
                emptyList(),
                emptyList(),
                emptyMap(),
            ).sortedForReport(byInterval) { _, _ -> "" }.groups,
        )
    }

    @Test
    fun namesEachRowAsItsOwnKind() {
        val asked = mutableSetOf<Pair<ReportGrouping, String?>>()
        val groups =
            ReportGroups(
                emptyList(),
                listOf(
                    ReportGroupRow(ReportRow("g2", 1, 1), listOf(ReportRow("c2", 1, 1), ReportRow("c1", 1, 1))),
                    ReportGroupRow(ReportRow("g1", 1, 1), emptyList()),
                ),
            )
        val result =
            CustomReportResult(
                "a",
                "b",
                listOf(ReportRow("g2", 1, 1), ReportRow("g1", 1, 1)),
                2,
                2,
                emptyList(),
                emptyList(),
                emptyMap(),
                groups,
            )
        val report = CustomReport("r", "R", grouping = ReportGrouping.CATEGORY_GROUP, sortBy = ReportSort.NAME)
        val sorted =
            result.sortedForReport(report) { grouping, row ->
                asked += grouping to row.key
                row.key.orEmpty()
            }
        assertEquals(listOf("g1", "g2"), sorted.rows.map { it.key })
        assertEquals(listOf("g1", "g2"), sorted.groups?.groups?.map { it.row.key })
        assertEquals(
            listOf("c1", "c2"),
            sorted.groups
                ?.groups
                ?.last()
                ?.categories
                ?.map { it.key },
        )
        assertEquals(
            setOf(ReportGrouping.CATEGORY_GROUP, ReportGrouping.GROUP, ReportGrouping.CATEGORY),
            asked.map { it.first }.toSet(),
        )
        assertEquals(setOf("c1", "c2"), asked.filter { it.first == ReportGrouping.CATEGORY }.map { it.second }.toSet())
    }
}
