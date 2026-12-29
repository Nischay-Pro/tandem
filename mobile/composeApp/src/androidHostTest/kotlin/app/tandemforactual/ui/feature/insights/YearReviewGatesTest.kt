package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.appCounting
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.design.icons.ConceptIcons
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class YearReviewGatesTest {
    private val spent =
        listOf(
            row("january-before", "checking", -1_000, "2025-01-10"),
            row("january", "checking", -2_000, "2026-01-10"),
        )

    @Test
    fun theYearBeforeAndTheBudgetAreComparedWhenEveryAmountConverts() {
        val figures = figures(spent)

        assertEquals(YearReviewComparison(1_000), figures.previousYear)
        assertEquals(YearReviewBudgetPerformance(8_000, 2_000, 1), figures.budget)
    }

    @Test
    fun anUnconvertedAmountThisYearDropsBothComparisons() {
        val figures = figures(spent + row("abroad", "euro", -500, "2026-01-11"))

        assertNull(figures.previousYear)
        assertNull(figures.budget)
    }

    @Test
    fun anUnconvertedAmountTheYearBeforeDropsThatComparisonOnly() {
        val figures = figures(spent + row("abroad", "euro", -500, "2025-01-11"))

        assertNull(figures.previousYear)
        assertEquals(YearReviewBudgetPerformance(8_000, 2_000, 1), figures.budget)
    }

    @Test
    fun monthsThatDoNotStartOnTheFirstHaveNoBudgetLine() {
        assertNull(figures(spent, MonthStart(25, previousWorkingDay = false)).budget)
        assertNull(figures(spent, MonthStart(1, previousWorkingDay = true)).budget)
    }

    @Test
    fun aHiddenAmountIsSizedTheSameHoweverLongItIs() {
        assertEquals(yearReviewSizingText(true, "1.00"), yearReviewSizingText(true, "1,234,567,890.00"))
        assertNotEquals(yearReviewSizingText(false, "1.00"), yearReviewSizingText(false, "1,234,567,890.00"))
    }

    @Test
    fun hiddenNamesLeaveEveryCategoryTheSameIcon() {
        val state =
            AppState().apply {
                privacyModeEnabled = true
                privacyMaskNames = true
            }

        val icon = state.yearReviewCategoryIcon(YearReviewCategory("fuel", "Fuel", 1))

        assertEquals(null to ConceptIcons.category, icon)
    }

    private fun figures(
        rows: List<SearchableBudgetTransaction>,
        monthStart: MonthStart = MonthStart(1, previousWorkingDay = false),
    ): YearReviewFigures =
        appCounting(
            rows,
            CountingRecordSet(
                listOf(record("category", "food", json = """{"cat_group":"living"}""")),
                emptyList(),
                emptyList(),
                listOf(record("account", "checking", json = "{}"), record("account", "euro", json = "{}")),
            ),
            mapOf("euro" to "EUR"),
            "USD",
            emptyList(),
            monthStart,
        ).yearReviewFigures(
            2026,
            "2026-01-31",
            RecordNames(
                categories = mapOf("food" to "Food"),
                payees = emptyMap(),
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
            ),
            budgetedByMonth = mapOf(1 to 8_000L),
        )

    private fun row(
        id: String,
        account: String,
        amount: Long,
        date: String,
    ) = SearchableBudgetTransaction(id, date, account, "food", null, amount, null, null, null, null, null, false)
}
