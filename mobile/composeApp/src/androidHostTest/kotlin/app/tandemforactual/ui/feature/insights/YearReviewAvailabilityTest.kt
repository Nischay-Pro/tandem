package app.tandemforactual.ui.feature.insights

import kotlin.test.Test
import kotlin.test.assertEquals

class YearReviewAvailabilityTest {
    @Test
    fun currentYearUnlocksOnDecemberFirstWithoutOfferingFutureYears() {
        val months = listOf("2017-01", "2018-12", "2025-06", "2026-01", "2027-01")

        assertEquals(listOf(2025, 2018, 2017), availableReviewYears(months, 2026, includeCurrent = false))
        assertEquals(listOf(2026, 2025, 2018, 2017), availableReviewYears(months, 2026, includeCurrent = true))
    }

    @Test
    fun newBudgetGetsOnlyTheCurrentYearAfterItUnlocks() {
        assertEquals(emptyList(), availableReviewYears(emptyList(), 2026, includeCurrent = false))
        assertEquals(listOf(2026), availableReviewYears(emptyList(), 2026, includeCurrent = true))
    }

    @Test
    fun unlockedCurrentYearAppearsEvenBeforeItsFirstTransaction() {
        assertEquals(
            listOf(2026, 2025, 2018, 2017),
            availableReviewYears(listOf("2017-01", "2018-12", "2025-06"), 2026, includeCurrent = true),
        )
    }

    @Test
    fun countdownHandlesYearStartNovemberAndLeapYears() {
        assertEquals(334, daysUntilDecemberFirst("2027-01-01"))
        assertEquals(1, daysUntilDecemberFirst("2027-11-30"))
        assertEquals(335, daysUntilDecemberFirst("2028-01-01"))
    }
}
