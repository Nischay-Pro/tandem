package app.tandemforactual.ui.feature.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YearReviewSharesTest {
    @Test
    fun barsAreProportionalAndEmptyWithoutAnAmount() {
        assertEquals(0.25f, yearReviewFraction(25, 100))
        assertEquals(1f, yearReviewFraction(100, 100))
        assertEquals(0f, yearReviewFraction(0, 100))
        assertEquals(0f, yearReviewFraction(-5, 100))
        assertEquals(0f, yearReviewFraction(5, 0))
        assertEquals(0.5f, yearReviewFraction(Long.MAX_VALUE / 2, Long.MAX_VALUE))
    }

    @Test
    fun sharesAreOfAllSpending() {
        assertEquals(25, yearReviewPercent(25, 100))
        assertEquals(0, yearReviewPercent(1, 1_000_000))
        assertEquals(100, yearReviewPercent(Long.MAX_VALUE, Long.MAX_VALUE))
        assertNull(yearReviewPercent(0, 100))
        assertNull(yearReviewPercent(10, 0))
        assertEquals(100L, yearReviewShareBase(100, listOf(40, 30)))
        assertEquals(120L, yearReviewShareBase(100, listOf(90, 30, -20)))
    }

    @Test
    fun moneyBarSplitsWhereSpendingAndMoneyInMeet() {
        assertEquals(YearReviewSplit(0.75f, 1f, over = false), yearReviewSplit(100, 75))
        assertEquals(YearReviewSplit(1f, 1f, over = false), yearReviewSplit(100, 100))
        assertEquals(YearReviewSplit(0f, 1f, over = false), yearReviewSplit(100, -5))
        assertEquals(YearReviewSplit(0f, 0f, over = false), yearReviewSplit(0, 0))
    }

    @Test
    fun overspendingRunsPastMoneyIn() {
        assertEquals(YearReviewSplit(0.5f, 1f, over = true), yearReviewSplit(100, 200))
        assertEquals(YearReviewSplit(0f, 1f, over = true), yearReviewSplit(0, 200))
    }

    @Test
    fun aRiseInDebtAndAFallInNetWorthAreNamedAsSuch() {
        assertEquals(YearReviewTrend.UP, yearReviewDebtTrend(-500))
        assertEquals(YearReviewTrend.DOWN, yearReviewDebtTrend(500))
        assertEquals(YearReviewTrend.SAME, yearReviewDebtTrend(0))
        assertEquals(YearReviewTrend.DOWN, yearReviewTrend(-1))
        assertEquals(YearReviewTrend.UP, yearReviewTrend(1))
    }

    @Test
    fun partsStillAddUpWhenDebtRoseAndNetWorthFell() {
        val remainder = yearReviewRemainder(-600, listOf(200, -500))
        assertEquals(-300L, remainder)
        assertEquals(
            listOf(YearReviewStep(0.75f, 1f), YearReviewStep(1f, 0.375f), YearReviewStep(0.375f, 0f)),
            yearReviewWaterfall(listOf(200, -500, -300)),
        )
    }

    @Test
    fun remainderMakesThePartsAddUpToTheTotal() {
        assertEquals(70L, yearReviewRemainder(100, listOf(50, -20)))
        assertEquals(-30L, yearReviewRemainder(0, listOf(30)))
        assertNull(yearReviewRemainder(null, listOf(30)))
    }

    @Test
    fun waterfallStepsEndOnTheTotalOnOneScale() {
        val steps = yearReviewWaterfall(listOf(50, -20, 70))
        assertEquals(
            listOf(YearReviewStep(0f, 0.5f), YearReviewStep(0.5f, 0.3f), YearReviewStep(0.3f, 1f)),
            steps,
        )
        assertEquals(listOf(YearReviewStep(1f, 0f)), yearReviewWaterfall(listOf(-10)))
        assertEquals(listOf(YearReviewStep(0f, 0f)), yearReviewWaterfall(listOf(0)))
    }
}
