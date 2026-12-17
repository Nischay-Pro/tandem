package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.TrendBaseline
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.appCounting
import app.tandemforactual.ui.core.state.record
import kotlin.test.Test
import kotlin.test.assertEquals

class InsightCountingTest {
    private fun row(
        id: String,
        amount: Long,
        category: String? = null,
        payee: String? = null,
        date: String = "2026-12-05",
    ) = SearchableBudgetTransaction(id, date, "checking", category, payee, amount, null, null, null, null, null, payee != null)

    private val rows =
        listOf(
            row("pay", 165_000, "salary", date = "2026-12-01"),
            row("groceries", -4_000, "food", date = "2026-12-03"),
            row("move", -20_000, payee = "toSavings", date = "2026-12-04"),
            row("invest", -30_000, "saving", payee = "toBrokerage"),
            row("loose", -700, date = "2026-12-06"),
            row("refund", 1_000, "food", date = "2026-12-07"),
            row("november", -5_000, "food", date = "2026-11-10"),
            row("later", -9_000, "food", date = "2026-12-28"),
        )

    private val counting =
        appCounting(
            rows,
            CountingRecordSet(
                listOf(
                    record("category", "salary", json = """{"cat_group":"income"}"""),
                    record("category", "food", json = """{"cat_group":"living"}"""),
                    record("category", "saving", json = """{"cat_group":"living"}"""),
                ),
                listOf(record("category_group", "income", json = """{"is_income":true}""")),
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

    private val december = counting.window("2026-12", TODAY)

    @Test
    fun trendsSpendWhatCountingCounts() {
        val report = counting.spendingTrends("2026-12", TrendBaseline.LAST_MONTH, TODAY)
        assertEquals(counting.flows(december).spendingMinor, report.total.currentMinor)
        assertEquals(33_000, report.total.currentMinor)
        assertEquals(5_000, report.total.baselineMinor)
    }

    @Test
    fun theForecastSpendsWhatCountingCountsAndItsBudgetIsWhatWasAssigned() {
        val month =
            LiveBudgetMonthSummary(
                toBudgetMinor = 0,
                incomeAvailableMinor = null,
                totalBudgetedMinor = null,
                totalSpentMinor = null,
                groups =
                    listOf(
                        LiveCategoryGroupSummary(
                            "living",
                            "Living",
                            listOf(
                                LiveCategorySummary("food", "Food", 10_000, -3_000, 12_000),
                                LiveCategorySummary("saving", "Saving", 20_000, -30_000, 2_500_000),
                            ),
                        ),
                        LiveCategoryGroupSummary(
                            "income",
                            "Income",
                            listOf(LiveCategorySummary("salary", "Salary", 0, 165_000, 165_000)),
                            isIncome = true,
                        ),
                    ),
            )
        val forecast = counting.spendingForecast(month, TODAY)
        assertEquals(counting.flows(december).spendingMinor, forecast.spentMinor)
        assertEquals(30_000, forecast.limitMinor)
        assertEquals(15_000, forecast.categories.single { it.categoryId == "food" }.limitMinor)
        assertEquals(forecast.projectedMinor, forecast.budgetedProjectedMinor)
        assertEquals(0, counting.spendingForecast(null, TODAY).limitMinor)
    }

    @Test
    fun biggestPurchasesAreCountedSpendingOnly() {
        val items =
            counting.biggestPurchaseItems(
                december,
                rows,
                RecordNames(emptyMap(), emptyMap(), emptyMap(), RecordNameFallbacks("", "", "", "", "", "")),
                TODAY,
                ENGLISH_TRANSACTION_DATE_LABELS,
            )
        assertEquals(listOf("invest", "groceries"), items.map { it.recordId })
        assertEquals(
            counting
                .rows(december)
                .rows
                .filter { it.transaction.categoryId != null && it.amountMinor < 0 && it.transaction.categoryId != "salary" }
                .sumOf { it.amountMinor },
            items.sumOf { it.amountMinorUnits },
        )
    }
}

private const val TODAY = "2026-12-15"
