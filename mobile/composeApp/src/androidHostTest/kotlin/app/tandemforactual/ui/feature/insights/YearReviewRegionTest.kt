package app.tandemforactual.ui.feature.insights

import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.theme.TandemSeason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class YearReviewRegionTest {
    @Test
    fun onlySouthernRegionsEndTheYearInSummer() {
        listOf("AU", "NZ", "za", "AR").forEach { assertTrue(yearReviewIsSouthern(it), it) }
        listOf("US", "IN", "DE", "KE", "EC", "ID", "", null).forEach { assertFalse(yearReviewIsSouthern(it), "$it") }
    }

    @Test
    fun aSouthernRideEndsInASummerNightWithoutSnow() {
        val seasons = List(9) { yearReviewSeason(it, 9, southern = true) }
        assertEquals(List(9) { yearReviewSeason(it, 9) }.take(7), seasons.take(7))
        assertEquals(listOf(TandemSeason.MILD_WINTER, TandemSeason.SUMMER_NIGHT), seasons.takeLast(2))
        assertEquals(TandemSeason.SPRING_MORNING, yearReviewSeason(0, 1, southern = true))
    }

    @Test
    fun theHotDogComboCostsOneFiftyInTheUnitedStatesAndCanada() {
        listOf("US" to "USD", "CA" to "CAD").forEach { (region, currency) ->
            val treat = requireNotNull(yearReviewLocals(region, currency).treat)
            assertEquals("$" to 150L, treat.symbol to treat.priceMinor, region)
        }
    }

    @Test
    fun heightsAreInFeetOnlyWhereFeetAreUsual() {
        assertTrue(yearReviewUsesFeet("US"))
        assertFalse(yearReviewUsesFeet("DE"))
        assertFalse(yearReviewUsesFeet(null))
    }

    @Test
    fun aHeightIsRoundedToOneDecimalInEitherUnit() {
        val point = DecimalSeparators(decimal = '.', grouping = ',')
        assertEquals("8.4", yearReviewHeightNumber(840, feet = false, point))
        assertEquals("27.6", yearReviewHeightNumber(840, feet = true, point))
        assertEquals("0.4", yearReviewHeightNumber(12, feet = true, point))
    }
}
