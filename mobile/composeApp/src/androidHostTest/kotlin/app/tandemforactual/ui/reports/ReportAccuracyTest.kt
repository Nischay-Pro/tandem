package app.tandemforactual.ui.reports

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.OTHER_CATEGORY_CHART_ID
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.feature.reports.BudgetedSpentPoint
import app.tandemforactual.ui.feature.reports.CategorySpendingPoint
import app.tandemforactual.ui.feature.reports.MonthlyIncomeSpendingAggregate
import app.tandemforactual.ui.feature.reports.MonthlyMoneyPoint
import app.tandemforactual.ui.feature.reports.ReportDataBundle
import app.tandemforactual.ui.feature.reports.budgetedSpentPoints
import app.tandemforactual.ui.feature.reports.categoryCardRows
import app.tandemforactual.ui.feature.reports.createReportHistoryWindow
import app.tandemforactual.ui.feature.reports.createReportWindow
import app.tandemforactual.ui.feature.reports.money
import app.tandemforactual.ui.feature.reports.monthlyMoneyPoints
import app.tandemforactual.ui.feature.reports.monthlySpendingAverage
import app.tandemforactual.ui.feature.reports.reportSummary
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_summary_average_monthly
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportAccuracyTest {
    @Test
    fun averageMonthlySpendingCountsOnlyMonthsSinceTheFirstActivity() {
        val window = createReportWindow("2025-12", ReportPeriodMode.RANGE, 12)!!
        val monthly =
            monthlyMoneyPoints(
                listOf(
                    MonthlyIncomeSpendingAggregate("2025-10", 500_000, 30_000),
                    MonthlyIncomeSpendingAggregate("2025-11", 500_000, 60_000),
                    MonthlyIncomeSpendingAggregate("2025-12", 500_000, 90_000),
                ),
                window,
            )
        val data = ReportDataBundle(emptyList(), monthly, monthly, emptyList(), emptyList(), null)

        val summary = reportSummary(ReportKind.SPENDING_OVER_TIME, data)

        assertEquals(pluralUiText(Res.plurals.reports_summary_average_monthly, 3, data.money(60_000), formatInteger(3)), summary)
    }

    @Test
    fun averageMonthlySpendingLeavesOutTheCurrentPartialMonth() {
        val points =
            listOf(
                point("2026-08", 0),
                point("2026-09", 40_000),
                point("2026-10", 0),
                point("2026-11", 5_000),
            )

        val average = monthlySpendingAverage(points, currentMonthId = "2026-11")!!

        assertEquals(20_000L, average.averageMinor)
        assertEquals(2, average.monthCount)
        assertEquals(false, average.isCurrentMonthSoFar)
    }

    @Test
    fun averageMonthlySpendingFallsBackToTheCurrentMonthSoFar() {
        val points = listOf(point("2026-10", 0), point("2026-11", 5_000))

        val average = monthlySpendingAverage(points, currentMonthId = "2026-11")!!

        assertEquals(5_000L, average.averageMinor)
        assertEquals(1, average.monthCount)
        assertTrue(average.isCurrentMonthSoFar)
        assertNull(monthlySpendingAverage(listOf(point("2026-10", 0)), currentMonthId = "2026-11"))
    }

    @Test
    fun budgetedAndSpentLeavesOutIncomeAndHiddenCategories() {
        val window = createReportWindow("2025-02", ReportPeriodMode.MONTH, 1)!!
        val points =
            budgetedSpentPoints(
                listOf(
                    budgetMonth(
                        "2025-02",
                        """{"categoryGroups":[
                            {"id":"g","categories":[
                                {"id":"food","name":"Groceries","budgeted":10000},
                                {"id":"old","name":"Old","budgeted":0,"hidden":true}]},
                            {"id":"hg","hidden":true,"categories":[{"id":"gift","name":"Gifts","budgeted":0}]},
                            {"id":"inc","is_income":true,"categories":[{"id":"salary","name":"Salary","budgeted":500000}]}]}""",
                    ),
                ),
                mapOf("food" to 8_000L, "car" to 1_000L),
                window,
                emptyMap(),
                countHidden = false,
            )

        assertEquals(listOf("food", "car"), points.map(BudgetedSpentPoint::categoryId))
        assertEquals(10_000L, points.sumOf(BudgetedSpentPoint::budgetedMinor))
    }

    @Test
    fun budgetedAndSpentCountsHiddenCategoriesWhenSpendingDoes() {
        val window = createReportWindow("2025-02", ReportPeriodMode.MONTH, 1)!!
        val points =
            budgetedSpentPoints(
                listOf(
                    budgetMonth(
                        "2025-02",
                        """{"categoryGroups":[
                            {"id":"g","categories":[
                                {"id":"food","name":"Groceries","budgeted":10000},
                                {"id":"old","name":"Old","budgeted":500,"hidden":true},
                                {"id":"gone","name":"Gone","budgeted":700,"deleted":true}]},
                            {"id":"hg","hidden":true,"categories":[{"id":"gift","name":"Gifts","budgeted":300}]},
                            {"id":"inc","is_income":true,"categories":[{"id":"salary","name":"Salary","budgeted":500000}]}]}""",
                    ),
                ),
                mapOf("food" to 8_000L, "old" to 3_000L, "gift" to 2_000L, "refunds" to -400L),
                window,
                emptyMap(),
                countHidden = true,
            )

        assertEquals(listOf("food", "old", "gift", "refunds"), points.map(BudgetedSpentPoint::categoryId))
        assertEquals(10_800L, points.sumOf(BudgetedSpentPoint::budgetedMinor))
        assertEquals(-400L, points.last().spentMinor)
    }

    @Test
    fun allTimeBudgetedAndSpentStopsAtThisMonth() {
        val window = createReportHistoryWindow(listOf("2025-01", "2025-02"), "2025-02-10")!!

        fun month(
            id: String,
            budgeted: Int,
        ) = budgetMonth(id, """{"categoryGroups":[{"id":"g","categories":[{"id":"food","name":"Food","budgeted":$budgeted}]}]}""")

        val points =
            budgetedSpentPoints(
                listOf(month("2025-01", 10_000), month("2025-02", 12_000), month("2025-03", 50_000)),
                mapOf("food" to 4_000L),
                window,
                emptyMap(),
                countHidden = true,
            )

        assertEquals(22_000L, points.single().budgetedMinor)
        assertEquals(4_000L, points.single().spentMinor)
    }

    @Test
    fun categoryCardListsTopFiveAndGroupsTheRestAsOther() {
        val categories = (1..8).map { CategorySpendingPoint("c$it", "Category $it", (10 - it) * 1_000L) }

        val rows = categoryCardRows(categories)

        assertEquals(listOf("c1", "c2", "c3", "c4", "c5", OTHER_CATEGORY_CHART_ID), rows.map(CategorySpendingPoint::categoryId))
        assertEquals(categories.sumOf(CategorySpendingPoint::spendingMinor), rows.sumOf(CategorySpendingPoint::spendingMinor))
        assertEquals(categories.take(6), categoryCardRows(categories.take(6)))
    }

    private fun point(
        monthId: String,
        spendingMinor: Long,
    ) = MonthlyMoneyPoint(monthId, monthId, 0, spendingMinor)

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
