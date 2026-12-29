package app.tandemforactual.ui.feature.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class YearReviewShopStreetTest {
    @Test
    fun theFirstPlacesShopStandsAtFullHeight() {
        assertEquals(1f, yearReviewShopHeight(470_974, 470_974, hidden = false))
    }

    @Test
    fun shopsGetShorterWithTheAmountDownToAHeightThatStillReads() {
        val heights = listOf(10_000L, 5_000L, 2_000L, 100L, 0L).map { yearReviewShopHeight(it, 10_000, hidden = false) }

        assertEquals(heights.sortedDescending(), heights)
        assertEquals(heights.size, heights.distinct().size)
        assertTrue(heights.all { it >= 0.35f })
    }

    @Test
    fun hiddenAmountsLeaveEveryShopTheSameHeight() {
        assertEquals(yearReviewShopHeight(10_000, 10_000, hidden = true), yearReviewShopHeight(100, 10_000, hidden = true))
    }
}
