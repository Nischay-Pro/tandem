package app.tandemforactual.ui.design.rows

import kotlin.test.Test
import kotlin.test.assertEquals

class MiddleEllipsisTextTest {
    @Test
    fun keepsTheStartAndEndOfWhatDoesNotFit() {
        assertEquals("budget-ex…2026.zip", middleEllipsized("budget-export-household-2026.zip", 18) { it.length })
    }

    @Test
    fun leavesWhatFitsWhole() {
        assertEquals("tandem.example.com", middleEllipsized("tandem.example.com", 18) { it.length })
    }

    @Test
    fun anAddressBreaksAfterItsSeparatorsNotInsideAWord() {
        assertEquals("budget.\u200Bexample.\u200Bcom", breakableAddress("budget.example.com"))
    }
}
