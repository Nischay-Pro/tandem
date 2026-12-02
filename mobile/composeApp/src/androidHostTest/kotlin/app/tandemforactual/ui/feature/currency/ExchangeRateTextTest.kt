package app.tandemforactual.ui.feature.currency

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExchangeRateTextTest {
    @Test
    fun ratesShowAsPlainDigitsWithEnoughPrecisionForWeakCurrencies() {
        assertEquals("1.08", formatRate(1.08))
        assertEquals("1.083456", formatRate(1.0834561))
        assertEquals("150.25", formatRate(150.25))
        assertEquals("0.0000393", formatRate(0.0000393))
        assertEquals("0.0000065", formatRate(6.5e-6))
        assertEquals("0.00000654321", formatRate(6.543211e-6))
        assertEquals("25445", formatRate(25_445.0))
    }

    @Test
    fun editingAStoredRateKeepsItsValue() {
        assertEquals("0.0000393", editableRate(0.0000393))
        assertEquals("0.0000123456789", editableRate(1.23456789e-5))
        assertEquals("1.08", editableRate(1.08))
        assertEquals("25445.2926209", editableRate(1.0 / 0.0000393))
    }

    @Test
    fun typedRatesAreSavedAsTyped() {
        assertEquals("0.0000393", typedRate(" 0,0000393 "))
        assertEquals("1.08", typedRate("1.08"))
        assertEquals("12", typedRate("12."))
        assertEquals(".5", typedRate(".5"))
        assertNull(typedRate("1e-5"))
        assertNull(typedRate("1.2.3"))
        assertNull(typedRate(""))
    }
}
