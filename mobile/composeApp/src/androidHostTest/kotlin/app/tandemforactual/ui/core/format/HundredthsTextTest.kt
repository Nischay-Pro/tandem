package app.tandemforactual.ui.core.format

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HundredthsTextTest {
    @Test
    fun hundredthsReadBackExactlyWithoutTrailingZeros() {
        assertEquals("7.5", 750L.hundredthsText())
        assertEquals("5.25", 525L.hundredthsText())
        assertEquals("2500.5", 250_050L.hundredthsText())
        assertEquals("60", 6_000L.hundredthsText())
        assertEquals("0", 0L.hundredthsText())
    }

    @Test
    fun typedTextBecomesHundredthsAndAThirdDecimalIsNeverRounded() {
        assertEquals(750L, "7.5".toHundredths())
        assertEquals(525L, "5.25".toHundredths())
        assertEquals(250_050L, "2500.5".toHundredths())
        assertNull("5.255".toHundredths())
        assertNull("".toHundredths())
        assertNull(null.toHundredths())
    }

    @Test
    fun everyStoredValueSurvivesBeingShownAndTypedBack() {
        listOf(0L, 1L, 99L, 100L, 750L, 525L, 250_050L, 99_999_999_999L).forEach { stored ->
            assertEquals(stored, stored.hundredthsText().toHundredths())
        }
    }
}
