package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.counting.UncategorizedOutflow
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.appCounting
import app.tandemforactual.ui.core.state.record
import kotlin.test.Test
import kotlin.test.assertEquals

class MonthReviewFiguresTest {
    private fun row(
        id: String,
        amount: Long,
        category: String? = null,
        payee: String? = null,
        date: String = "2026-12-05",
    ) = SearchableBudgetTransaction(id, date, "checking", category, payee, amount, null, null, null, null, null, payee != null)

    private val counting =
        appCounting(
            listOf(
                row("pay", 165_000, "salary", date = "2026-12-01"),
                row("tip", 2_500, date = "2026-12-02"),
                row("opening", 900_000, payee = "opening", date = "2026-12-01"),
                row("groceries", -4_000, "food"),
                row("refund", 1_000, "food"),
                row("rent", -100_000, "rent"),
                row("move", -20_000, payee = "toSavings"),
                row("invest", -30_000, "saving", payee = "toBrokerage"),
                row("loose", -700),
                row("later", -9_000, "food", date = "2026-12-28"),
            ),
            CountingRecordSet(
                listOf(
                    record("category", "salary", json = """{"cat_group":"income"}"""),
                    record("category", "food", json = """{"cat_group":"living"}"""),
                    record("category", "rent", json = """{"cat_group":"living"}"""),
                    record("category", "saving", json = """{"cat_group":"living"}"""),
                ),
                listOf(record("category_group", "income", json = """{"is_income":1}""")),
                listOf(
                    record("payee", "toSavings", json = """{"transfer_acct":"savings"}"""),
                    record("payee", "toBrokerage", json = """{"transfer_acct":"brokerage"}"""),
                    record("payee", "opening", json = """{"name":"Starting Balance"}"""),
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

    private val month =
        LiveBudgetMonthSummary(
            null,
            null,
            null,
            null,
            groups =
                listOf(
                    LiveCategoryGroupSummary("income", "Income", listOf(LiveCategorySummary("salary", "Salary", 0, 165_000, 0)), true),
                    LiveCategoryGroupSummary(
                        "living",
                        "Living",
                        listOf(
                            LiveCategorySummary("food", "Food", 50_000, -12_000, 38_000),
                            LiveCategorySummary("rent", "Rent", 100_000, -100_000, 0),
                            LiveCategorySummary("saving", "Saving", 30_000, -30_000, 25_000),
                        ),
                    ),
                ),
        )

    @Test
    fun moneyInAndOutEqualTheCountingModule() {
        val window = counting.window("2026-12", "2026-12-15")
        val figures = counting.monthReviewFigures(window, month)
        val flows = counting.flows(window)

        assertEquals(flows.incomeMinor, figures.incomeMinor)
        assertEquals(flows.spendingMinor, figures.spentMinor)
        assertEquals(167_500, figures.incomeMinor)
        assertEquals(133_000, figures.spentMinor)
        assertEquals(2, figures.deposits)
        assertEquals(3, figures.purchases)
        assertEquals(7, figures.countedRows)
        assertEquals(UncategorizedOutflow(1, 700), figures.flows.uncategorizedOutflow)
        assertEquals(
            listOf("rent" to -100_000L, "saving" to -30_000L, "food" to -3_000L),
            figures.topCategories.map { it.id to it.activityMinor },
        )
    }

    @Test
    fun withoutABudgetMonthThereAreNoCategoriesToName() {
        val figures = counting.monthReviewFigures(counting.window("2026-12", "2026-12-15"), null)

        assertEquals(emptyList(), figures.topCategories)
        assertEquals(133_000, figures.spentMinor)
    }

    @Test
    fun aMonthWithNothingCountedHasNoRows() {
        val figures = counting.monthReviewFigures(counting.window("2026-10", "2026-12-15"), month)

        assertEquals(0, figures.countedRows)
        assertEquals(0, figures.incomeMinor)
    }
}
