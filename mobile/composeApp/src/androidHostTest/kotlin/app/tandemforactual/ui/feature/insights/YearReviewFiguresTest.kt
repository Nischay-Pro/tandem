package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.appCounting
import app.tandemforactual.ui.core.state.record
import kotlin.test.Test
import kotlin.test.assertEquals

class YearReviewFiguresTest {
    @Test
    fun currentYearCountsNetSpendingAndComparesTheSameDates() {
        val counting =
            appCounting(
                listOf(
                    row("income", 100_000, "salary", date = "2026-01-02"),
                    row("large", -12_000, "food", "market", "2026-03-04"),
                    row("small", -5_000, "food", "market", "2026-03-04"),
                    row("refund", 4_000, "food", "market", "2026-03-04"),
                    row("transfer", -20_000, payee = "toSavings", date = "2026-03-05"),
                    row("uncategorized", -7_000, date = "2026-03-06"),
                    row("previous-in", -10_000, "food", "market", "2025-03-15"),
                    row("previous-out", -20_000, "food", "market", "2025-03-16"),
                    row("future", -30_000, "food", "market", "2026-12-28"),
                ),
                CountingRecordSet(
                    listOf(
                        record("category", "salary", json = """{"cat_group":"income"}"""),
                        record("category", "food", json = """{"cat_group":"living"}"""),
                    ),
                    listOf(record("category_group", "income", json = """{"is_income":true}""")),
                    listOf(record("payee", "toSavings", json = """{"transfer_acct":"savings"}""")),
                    listOf(record("account", "checking", json = "{}"), record("account", "savings", json = "{}")),
                ),
                emptyMap(),
                "USD",
                emptyList(),
                MonthStart(1, previousWorkingDay = false),
            )
        val names =
            RecordNames(
                categories = mapOf("food" to "Food", "salary" to "Salary"),
                payees = mapOf("market" to "Market"),
                accounts = emptyMap(),
                fallbacks =
                    RecordNameFallbacks(
                        "Uncategorized",
                        "Deleted category",
                        "No payee",
                        "Deleted payee",
                        "No account",
                        "Deleted account",
                    ),
            )

        val figures = counting.yearReviewFigures(2026, "2026-03-15", names)

        assertEquals(100_000, figures.incomeMinor)
        assertEquals(13_000, figures.spendingMinor)
        assertEquals(2, figures.purchaseCount)
        assertEquals(13_000, figures.months.single { it.month == 3 }.spendingMinor)
        assertEquals(listOf(YearReviewCategory("food", "Food", 13_000)), figures.categories)
        assertEquals("Market", figures.biggestPurchase?.payee)
        assertEquals(12_000, figures.biggestPurchase?.amountMinor)
        assertEquals(YearReviewBusiestDay("2026-03-04", 13_000, 2), figures.busiestDay)
        assertEquals(YearReviewComparison(10_000), figures.previousYear)
    }

    private fun row(
        id: String,
        amount: Long,
        category: String? = null,
        payee: String? = null,
        date: String = "2026-03-04",
    ) = SearchableBudgetTransaction(id, date, "checking", category, payee, amount, null, null, null, null, null, payee != null)
}
