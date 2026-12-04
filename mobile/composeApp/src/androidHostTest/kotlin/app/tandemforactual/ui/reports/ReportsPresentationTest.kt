package app.tandemforactual.ui.reports

import app.tandemforactual.data.database.AccountDayAggregate
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.CategoryMonthAggregate
import app.tandemforactual.data.database.MonthlyIncomeSpendingAggregate
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset
import app.tandemforactual.ui.feature.reports.BudgetedSpentPoint
import app.tandemforactual.ui.feature.reports.CategorySpendingPoint
import app.tandemforactual.ui.feature.reports.MonthlyMoneyPoint
import app.tandemforactual.ui.feature.reports.MonthlySpendingAverage
import app.tandemforactual.ui.feature.reports.NetWorthPoint
import app.tandemforactual.ui.feature.reports.OTHER_CATEGORY_CHART_ID
import app.tandemforactual.ui.feature.reports.ReportDataBundle
import app.tandemforactual.ui.feature.reports.budgetedSpentPoints
import app.tandemforactual.ui.feature.reports.budgetedSpentSummary
import app.tandemforactual.ui.feature.reports.categoryChartPoints
import app.tandemforactual.ui.feature.reports.categoryPercentage
import app.tandemforactual.ui.feature.reports.categorySpendingPoints
import app.tandemforactual.ui.feature.reports.categorySpendingSummary
import app.tandemforactual.ui.feature.reports.createReportHistoryWindow
import app.tandemforactual.ui.feature.reports.createReportWindow
import app.tandemforactual.ui.feature.reports.incomeSpendingSummary
import app.tandemforactual.ui.feature.reports.monthlyMoneyPoints
import app.tandemforactual.ui.feature.reports.netWorthPoints
import app.tandemforactual.ui.feature.reports.netWorthReportWindow
import app.tandemforactual.ui.feature.reports.netWorthSummary
import app.tandemforactual.ui.feature.reports.reportAxisValue
import app.tandemforactual.ui.feature.reports.reportMonthRangeLabel
import app.tandemforactual.ui.feature.reports.roundedReportAxisValues
import app.tandemforactual.ui.feature.reports.spendingOverTimeSummary
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_summary_average_monthly
import app.tandemforactual.ui.generated.resources.reports_summary_budgeted_spent
import app.tandemforactual.ui.generated.resources.reports_summary_category_spending
import app.tandemforactual.ui.generated.resources.reports_summary_earning_less
import app.tandemforactual.ui.generated.resources.reports_summary_earning_more
import app.tandemforactual.ui.generated.resources.reports_summary_earning_same
import app.tandemforactual.ui.generated.resources.reports_summary_net_worth
import app.tandemforactual.ui.generated.resources.reports_summary_no_monthly_spending
import app.tandemforactual.ui.generated.resources.reports_summary_spending_so_far
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportsPresentationTest {
    private val sameCurrency = BudgetCurrencyConverter(emptyMap(), "USD", emptyList())

    @Test
    fun reportWindowIncludesLeapDayAndCrossesYearBoundaries() {
        val leapYearWindow = createReportWindow("2024-03", ReportPeriodMode.RANGE, 3)
        assertEquals(listOf("2024-01", "2024-02", "2024-03"), leapYearWindow?.monthIds)
        assertEquals("2024-01-01", leapYearWindow?.startDate)
        assertEquals("2024-03-31", leapYearWindow?.throughDate)

        val yearBoundaryWindow = createReportWindow("2025-01", ReportPeriodMode.RANGE, 3)
        assertEquals(listOf("2024-11", "2024-12", "2025-01"), yearBoundaryWindow?.monthIds)
        assertEquals("2024-11-01", yearBoundaryWindow?.startDate)
        assertEquals("2025-01-31", yearBoundaryWindow?.throughDate)
        assertEquals(listOf("2025-01"), createReportWindow("2025-01", ReportPeriodMode.MONTH, 12)?.monthIds)
    }

    @Test
    fun netWorthRangeEndsThisMonthOrCoversTheWholeHistory() {
        val year = netWorthReportWindow(ReportRangePreset.LAST_12_MONTHS, "2026-11-11", listOf("2023-05"))!!
        assertEquals("2025-12", year.startMonthId)
        assertEquals("2026-11", year.endMonthId)
        assertEquals(12, year.monthCount)

        val all = netWorthReportWindow(ReportRangePreset.ALL_TIME, "2026-11-11", listOf("2023-05", "2026-01"))!!
        assertEquals("2023-05", all.startMonthId)
        assertTrue(all.allDates)
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("Dec 2025 – Nov 2026", reportMonthRangeLabel(year.startMonthId, year.endMonthId))
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun calendarYearRangesCoverThisYearSoFarAndAllOfLastYear() {
        val yearToDate = createReportWindow("2023-08", ReportPeriodMode.RANGE, ReportRangePreset.YEAR_TO_DATE, "2024-03-15")!!
        assertEquals("2024-01-01", yearToDate.startDate)
        assertEquals("2024-03-15", yearToDate.throughDate)
        assertEquals(listOf("2024-01", "2024-02", "2024-03"), yearToDate.monthIds)

        val lastYear = createReportWindow("2023-08", ReportPeriodMode.RANGE, ReportRangePreset.LAST_YEAR, "2024-03-15")!!
        assertEquals("2023-01-01", lastYear.startDate)
        assertEquals("2023-12-31", lastYear.throughDate)
        assertEquals(12, lastYear.monthCount)

        assertNull(createReportWindow("2024-03", ReportPeriodMode.RANGE, ReportRangePreset.YEAR_TO_DATE, "2024-03"))
        assertNull(createReportWindow("2024-03", ReportPeriodMode.RANGE, ReportRangePreset.YEAR_TO_DATE, "abcd-ef-gh"))
        assertNull(createReportWindow("2024-03", ReportPeriodMode.RANGE, ReportRangePreset.LAST_YEAR, ""))
    }

    @Test
    fun reportRangesSupportThreeYearsAndAllTime() {
        val threeYears =
            createReportWindow(
                "2026-11",
                ReportPeriodMode.RANGE,
                ReportRangePreset.LAST_3_YEARS,
                "2026-11-11",
            )
        assertEquals(36, threeYears?.monthCount)
        assertEquals("2023-12", threeYears?.startMonthId)
        assertEquals("2026-11", threeYears?.endMonthId)

        val allTime =
            createReportWindow(
                "2026-11",
                ReportPeriodMode.RANGE,
                ReportRangePreset.ALL_TIME,
                "2026-11-11",
                listOf("2023-05", "2024-12", "2026-01"),
            )!!
        assertTrue(allTime.allDates)
        assertEquals("2023-05", allTime.startMonthId)
        assertEquals("2026-11", allTime.endMonthId)
        assertEquals("2023-05-01", allTime.startDate)
        assertEquals("2026-11-11", allTime.throughDate)
        assertEquals(43, allTime.monthCount)
    }

    @Test
    fun axisValuesShortenLargeAmountsAndHideWithAmounts() {
        val yen = BudgetDisplaySettings("JPY", "¥", 0, null, false, null, false)
        val data = ReportDataBundle(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), yen)
        assertFalse(reportAxisValue(20_000, data).contains("K"))
        assertTrue(reportAxisValue(500_000, data).contains("K"))
        assertEquals("•••", reportAxisValue(500_000, data.copy(hideAmounts = true)))
    }

    @Test
    fun netWorthRangeAlwaysHasSixMonths() {
        val window = createReportWindow("2024-03", ReportPeriodMode.RANGE, ReportRangePreset.LAST_6_MONTHS, "2024-03-15")

        assertEquals(listOf("2023-10", "2023-11", "2023-12", "2024-01", "2024-02", "2024-03"), window?.monthIds)
    }

    @Test
    fun categoryPointsSumAcrossMonthsAndRankByAmount() {
        val points =
            categorySpendingPoints(
                listOf(
                    CategoryMonthAggregate("2025-01", "food", 12_000),
                    CategoryMonthAggregate("2025-02", "food", 8_000),
                    CategoryMonthAggregate("2025-01", "rent", 50_000),
                    CategoryMonthAggregate("2025-02", "other", 50_000),
                ),
                mapOf("food" to "Groceries", "rent" to "Rent", "other" to "Other"),
            )

        assertEquals(listOf("Other", "Rent", "Groceries"), points.map(CategorySpendingPoint::category))
        assertEquals(listOf(50_000L, 50_000L, 20_000L), points.map(CategorySpendingPoint::spendingMinor))
    }

    @Test
    fun categoryChartGroupsSmallSlicesAsOtherWithoutDroppingSpending() {
        val categories =
            buildList {
                add(CategorySpendingPoint("rent", "Rent", 4_500))
                add(CategorySpendingPoint("food", "Groceries", 4_500))
                repeat(8) { index -> add(CategorySpendingPoint("small-$index", "Small $index", 100)) }
            }

        val chartPoints = categoryChartPoints(categories)

        assertEquals(listOf("Rent", "Groceries", "Other"), chartPoints.map(CategorySpendingPoint::category))
        assertEquals(9_800L, chartPoints.sumOf(CategorySpendingPoint::spendingMinor))
        assertEquals(800L, chartPoints.last().spendingMinor)
        assertEquals(OTHER_CATEGORY_CHART_ID, chartPoints.last().categoryId)
    }

    @Test
    fun categoryPercentageShowsShareToOneDecimalAndHandlesWholePercentages() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("33.3%", categoryPercentage(1, 3))
            assertEquals("25%", categoryPercentage(1, 4))
            assertEquals("0%", categoryPercentage(0, 4))
            assertEquals("0%", categoryPercentage(4, 0))
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun categoryPercentageUsesTheCurrentLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val percentage = categoryPercentage(1, 3)
            assertTrue(percentage.contains("33,3"))
            assertTrue(percentage.contains("%"))
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun monthlyPointsFillMissingMonthsAndComputeNetInMinorUnits() {
        val window = createReportWindow("2025-03", ReportPeriodMode.RANGE, 3)!!
        val points =
            monthlyMoneyPoints(
                listOf(
                    MonthlyIncomeSpendingAggregate("2025-01", 300_000, 125_050),
                    MonthlyIncomeSpendingAggregate("2025-03", 100_000, 250_025),
                ),
                window,
            )

        assertEquals(window.monthIds, points.map(MonthlyMoneyPoint::monthId))
        assertEquals(listOf(300_000L, 0L, 100_000L), points.map(MonthlyMoneyPoint::incomeMinor))
        assertEquals(listOf(125_050L, 0L, 250_025L), points.map(MonthlyMoneyPoint::spendingMinor))
        assertEquals(listOf(174_950L, 0L, -150_025L), points.map(MonthlyMoneyPoint::netMinor))
    }

    @Test
    fun historicalMonthlyPointsSpanFromEarliestActivityThroughToday() {
        val window = createReportHistoryWindow(listOf("2024-12", "2025-02"), "2025-03-15")!!
        val points =
            monthlyMoneyPoints(
                listOf(
                    MonthlyIncomeSpendingAggregate("2024-12", 300_000, 125_050),
                    MonthlyIncomeSpendingAggregate("2025-02", 100_000, 250_025),
                ),
                window,
            )

        assertEquals(listOf("2024-12", "2025-01", "2025-02", "2025-03"), points.map(MonthlyMoneyPoint::monthId))
        assertEquals(listOf(300_000L, 0L, 100_000L, 0L), points.map(MonthlyMoneyPoint::incomeMinor))
    }

    @Test
    fun historicalWindowFallsBackToCurrentMonthWhenNoPriorMonthIsAvailable() {
        val window = createReportHistoryWindow(emptyList(), "2025-03-15")

        assertEquals(listOf("2025-03"), window?.monthIds)
        assertEquals("2025-03-01", window?.startDate)
        assertEquals("2025-03-15", window?.throughDate)
    }

    @Test
    fun budgetedAndSpentCombinesMonthlyPlansAndMarksOverspending() {
        val window = createReportWindow("2025-02", ReportPeriodMode.RANGE, 3)!!
        val points =
            budgetedSpentPoints(
                listOf(
                    budgetMonth(
                        "2024-12",
                        """{"categoryGroups":[{"id":"g","categories":[{"id":"food","name":"Groceries","budgeted":10000},{"id":"rent","name":"Rent","assigned":50000},{"id":"hidden","name":"Hidden","budgeted":99999,"hidden":true}]}]}""",
                    ),
                    budgetMonth(
                        "2025-01",
                        """{"categoryGroups":[{"id":"g","categories":[{"id":"food","name":"Groceries","budgeted":12000},{"id":"rent","name":"Rent","assigned":50000}]}]}""",
                    ),
                    budgetMonth(
                        "2025-02",
                        """{"categoryGroups":[{"id":"g","categories":[{"id":"food","name":"Groceries","budgeted":15000},{"id":"rent","name":"Rent","assigned":50000}]}]}""",
                    ),
                ),
                listOf(
                    CategoryMonthAggregate("2024-12", "food", 21_000),
                    CategoryMonthAggregate("2025-01", "food", 14_000),
                    CategoryMonthAggregate("2025-02", "food", 10_000),
                    CategoryMonthAggregate("2025-02", "car", 8_000),
                ),
                window,
                emptyMap(),
            ).associateBy(BudgetedSpentPoint::categoryId)

        assertEquals(setOf("food", "rent", "car"), points.keys)
        assertEquals("Groceries", points.getValue("food").category)
        assertEquals(37_000L, points.getValue("food").budgetedMinor)
        assertEquals(45_000L, points.getValue("food").spentMinor)
        assertTrue(points.getValue("food").isOverBudget)
        assertEquals(150_000L, points.getValue("rent").budgetedMinor)
        assertTrue(points.getValue("car").isOverBudget)
    }

    @Test
    fun netWorthWalksBackFromCurrentBalancesByAccountAndOmitsFutureMonths() {
        val accounts =
            listOf(
                LiveAccountSummary("savings", "Savings", 10_000, AccountKind.SAVINGS, offBudget = true),
                LiveAccountSummary("checking", "Checking", 5_000, AccountKind.BANK, offBudget = false),
                LiveAccountSummary("credit", "Credit card", -3_000, AccountKind.CREDIT_CARD, offBudget = false),
            )
        val points =
            netWorthPoints(
                listOf(
                    AccountDayAggregate("savings", "2024-03-10", 1_000),
                    AccountDayAggregate("checking", "2024-02-25", 300),
                    AccountDayAggregate("savings", "2024-02-20", -500),
                    AccountDayAggregate("checking", "2024-01-10", -200),
                    AccountDayAggregate("savings", "2024-01-15", 2_000),
                ),
                accounts,
                listOf("2024-01", "2024-02", "2024-03", "2024-04"),
                "2024-03-15",
                sameCurrency,
            )

        assertEquals(listOf("2024-01", "2024-02", "2024-03"), points.map(NetWorthPoint::monthId))
        assertEquals(listOf(11_200L, 11_000L, 12_000L), points.map(NetWorthPoint::allAccountsMinor))
        assertEquals(listOf(14_200L, 14_000L, 15_000L), points.map(NetWorthPoint::allAccountsAssetsMinor))
        assertEquals(listOf(3_000L, 3_000L, 3_000L), points.map(NetWorthPoint::allAccountsDebtsMinor))
    }

    @Test
    fun netWorthConvertsForeignAccountsAndLeavesOutOnesWithoutARate() {
        val accounts =
            listOf(
                LiveAccountSummary("checking", "Checking", 10_000, AccountKind.BANK, offBudget = false),
                LiveAccountSummary("euro", "Euro savings", 20_000, AccountKind.SAVINGS, offBudget = false),
                LiveAccountSummary("yen", "Yen card", -50_000, AccountKind.CREDIT_CARD, offBudget = false),
            )
        val converter =
            BudgetCurrencyConverter(
                mapOf("euro" to "EUR", "yen" to "JPY"),
                "USD",
                listOf(ExchangeRate("USD", "EUR", "0.5", "2025-01-01")),
            )

        val points =
            netWorthPoints(
                listOf(AccountDayAggregate("euro", "2025-02-10", 2_000)),
                accounts,
                listOf("2025-01", "2025-02"),
                "2025-02-15",
                converter,
            )

        assertEquals(listOf(46_000L, 50_000L), points.map(NetWorthPoint::allAccountsMinor))
        assertEquals(listOf(0L, 0L), points.map(NetWorthPoint::allAccountsDebtsMinor))
        assertEquals(converter.total(accounts.map { it.id to it.balanceMinor }).totalMinor, points.last().allAccountsMinor)
    }

    @Test
    fun netWorthConvertsEachMonthWithTheRateFromThatMonthsEnd() {
        val accounts = listOf(LiveAccountSummary("euro", "Euro savings", 10_000, AccountKind.SAVINGS, offBudget = false))
        val converter =
            BudgetCurrencyConverter(
                mapOf("euro" to "EUR"),
                "USD",
                listOf(
                    ExchangeRate("EUR", "USD", "1.5", "2025-01-20"),
                    ExchangeRate("EUR", "USD", "2", "2025-02-28"),
                    ExchangeRate("EUR", "USD", "3", "2025-04-01"),
                ),
            )

        val points =
            netWorthPoints(
                emptyList(),
                accounts,
                listOf("2024-12", "2025-01", "2025-02", "2025-03", "2025-04"),
                "2025-04-10",
                converter,
            )

        assertEquals(listOf(15_000L, 15_000L, 20_000L, 20_000L, 30_000L), points.map(NetWorthPoint::allAccountsMinor))
        assertEquals(converter.total(accounts.map { it.id to it.balanceMinor }).totalMinor, points.last().allAccountsMinor)
    }

    @Test
    fun netWorthCanBeNegativeWhenDebtsExceedAssets() {
        val points =
            netWorthPoints(
                emptyList(),
                listOf(LiveAccountSummary("credit", "Credit card", -25_000, AccountKind.CREDIT_CARD, offBudget = false)),
                listOf("2025-01"),
                "2025-01-31",
                sameCurrency,
            )

        assertEquals(-25_000L, points.single().allAccountsMinor)
        assertEquals(0L, points.single().allAccountsAssetsMinor)
        assertEquals(25_000L, points.single().allAccountsDebtsMinor)
    }

    @Test
    fun reportChartAxisUsesRoundedTicksForNegativePositiveAndMixedRanges() {
        val allNegative = roundedReportAxisValues(-38_766_000.0, -10_000_000.0)
        val allPositive = roundedReportAxisValues(0.0, 3_710_000.0)
        val mixed = roundedReportAxisValues(-38_766_000.0, 2_871_000.0)

        assertTrue(allNegative.size in 4..6)
        assertTrue(allNegative.all { it % 10_000_000L == 0L })
        assertTrue(allNegative.last() < 0L)
        assertTrue(allPositive.size in 4..6)
        assertTrue(allPositive.all { it % 1_000_000L == 0L })
        assertEquals(0L, allPositive.last())
        assertTrue(mixed.size in 4..6)
        assertTrue(mixed.all { it % 10_000_000L == 0L })
        assertTrue(0L in mixed)
    }

    @Test
    fun netWorthIsEmptyWhenNoCurrentBalancesAreAvailable() {
        assertTrue(netWorthPoints(emptyList(), emptyList(), listOf("2025-01"), "2025-01-31", sameCurrency).isEmpty())
        assertTrue(
            netWorthPoints(
                emptyList(),
                listOf(LiveAccountSummary("checking", "Checking", null, AccountKind.BANK, offBudget = false)),
                listOf("2025-01"),
                "2025-01-31",
                sameCurrency,
            ).isEmpty(),
        )
    }

    @Test
    fun reportSummariesUseProvidedCurrencyAndCountFormatters() {
        val currency: (Long) -> String = { "¢$it" }
        val count: (Int) -> String = { "n=$it" }

        assertEquals(
            pluralUiText(Res.plurals.reports_summary_category_spending, 2, "¢350", "n=2"),
            categorySpendingSummary(350, 2, currency, count),
        )
        assertEquals(
            pluralUiText(Res.plurals.reports_summary_average_monthly, 3, "¢100", "n=3"),
            spendingOverTimeSummary(MonthlySpendingAverage(100, 3, false), currency, count),
        )
        assertEquals(
            uiText(Res.string.reports_summary_spending_so_far, "¢40"),
            spendingOverTimeSummary(MonthlySpendingAverage(40, 1, true), currency, count),
        )
        assertEquals(uiText(Res.string.reports_summary_no_monthly_spending), spendingOverTimeSummary(null, currency, count))
        assertEquals(uiText(Res.string.reports_summary_earning_more), incomeSpendingSummary(200))
        assertEquals(uiText(Res.string.reports_summary_earning_less), incomeSpendingSummary(-200))
        assertEquals(uiText(Res.string.reports_summary_earning_same), incomeSpendingSummary(0))
        assertEquals(uiText(Res.string.reports_summary_budgeted_spent, "¢300", "¢500"), budgetedSpentSummary(500, 300, currency))
        assertEquals(uiText(Res.string.reports_summary_net_worth, "¢750", "March 2025"), netWorthSummary(750, "March 2025", currency))
    }

    private fun budgetMonth(
        monthId: String,
        json: String,
    ) = BudgetRecordEntity(
        budgetId = "budget",
        recordType = "budget-month",
        recordId = monthId,
        remoteJson = json,
        remoteRevision = "revision-$monthId",
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "generation",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = monthId,
    )
}
