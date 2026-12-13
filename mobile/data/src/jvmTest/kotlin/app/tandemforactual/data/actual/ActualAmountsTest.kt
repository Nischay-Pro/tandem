package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals

class ActualAmountsTest {
    @Test
    fun hundredthsConvertBothWays() {
        assertEquals(12.34, ActualAmounts.toMajor(1234.0))
        assertEquals(-1234.0, ActualAmounts.toMinor(-12.34), 1e-9)
    }

    @Test
    fun plainTextKeepsBothDecimalsAndTheSign() {
        assertEquals("12.05", ActualAmounts.plainText(1205))
        assertEquals("-0.07", ActualAmounts.plainText(-7))
        assertEquals("3.00", ActualAmounts.plainText(300))
    }
}
