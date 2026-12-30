package app.tandemforactual.ui.feature.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearReviewEndingAndPosterTest {
    @Test
    fun aLargeShareKeptIsSaidFirst() {
        assertEquals(YearReviewEnding.Kept(25), yearReviewEnding(report(income = 1_000, spending = 750, debt = 100)))
    }

    @Test
    fun aHardYearStillEndsOnSomethingTrue() {
        assertEquals(YearReviewEnding.DebtDown, yearReviewEnding(report(income = 100, spending = 200, debt = 100)))
        assertEquals(YearReviewEnding.SpentLess(20), yearReviewEnding(report(income = 100, spending = 200, before = 250)))
        assertEquals(YearReviewEnding.Tracked(12), yearReviewEnding(report(income = 100, spending = 200, days = 12)))
        assertNull(yearReviewEnding(report()))
    }

    @Test
    fun aPictureLeavesAmountsOutUnlessAskedFor() {
        val report = report(income = 1_000, spending = 1_200, days = 3)

        assertFalse(yearReviewPosterLines(report, includeAmounts = false).any { it.figure == YearReviewPosterFigure.SPENT })
        assertEquals(
            YearReviewPosterLine(YearReviewPosterFigure.OVER, 200),
            yearReviewPosterLines(report, includeAmounts = true)[2],
        )
        assertTrue(yearReviewPosterOffersAmounts(report, amountsHidden = false))
        assertFalse(yearReviewPosterOffersAmounts(report, amountsHidden = true))
    }

    @Test
    fun aPictureWithoutAmountsCountsPurchasesAndCategories() {
        val spent = listOf("food", "rent").map { YearReviewCategory(it, it, 100) }
        val report = report(days = 3).copy(allCategorySpending = spent)

        assertEquals(
            listOf(
                YearReviewPosterLine(YearReviewPosterFigure.PURCHASES, 3),
                YearReviewPosterLine(YearReviewPosterFigure.CATEGORIES, 2),
            ),
            yearReviewPosterLines(report, includeAmounts = false),
        )
    }

    @Test
    fun aYearJustUnderFivePercentLeftOverIsNotAClearlyGoodOne() {
        val kept = { spending: Long -> report(income = 1_000, spending = spending).copy(cardDebtGrew = false) }

        assertTrue(yearReviewClearlyGoodYear(kept(950)))
        assertFalse(yearReviewClearlyGoodYear(kept(956)))
    }

    private fun report(
        income: Long = 0,
        spending: Long = 0,
        before: Long? = null,
        debt: Long? = null,
        days: Int = 0,
    ) = YearReviewFigures(
        year = 2026,
        throughDate = "2026-12-31",
        incomeMinor = income,
        spendingMinor = spending,
        purchaseCount = days,
        purchaseDayCount = days,
        months = emptyList(),
        categories = emptyList(),
        allCategorySpending = emptyList(),
        categoryPurchaseCounts = emptyList(),
        debtBalanceReductionMinor = debt,
        payees = emptyList(),
        largestPurchases = emptyList(),
        smallestPurchase = null,
        mostExpensiveDay = null,
        leastExpensiveDay = null,
        weekdayPurchaseCounts = emptyList(),
        busiestDay = null,
        previousYear = before?.let(::YearReviewComparison),
        netWorthChangeMinor = null,
        accountClassChanges = emptyList(),
        unconvertedTransactionCurrencies = emptySet(),
        missingRateCurrencies = emptySet(),
    )
}
