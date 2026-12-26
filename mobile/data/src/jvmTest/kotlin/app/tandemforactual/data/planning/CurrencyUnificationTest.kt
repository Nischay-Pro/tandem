package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ACTUAL_CURRENCIES
import app.tandemforactual.data.orders.parseOrderAmount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CurrencyUnificationTest {
    @Test
    fun invertExchangeRateUsesExactDecimalMath() {
        assertEquals("0.5", invertExchangeRate("2"))
        assertEquals("0.8", invertExchangeRate("1.25"))
        assertEquals("4", invertExchangeRate("0.25"))
        assertEquals("10", invertExchangeRate("0.1"))
        assertEquals("0.01", invertExchangeRate("100"))
        assertEquals("0.81", invertExchangeRate("1.234567890123456789")?.take(4))
        assertEquals("2", invertExchangeRate("0.5000000000000000000"))
        assertEquals("10000000000000000000", invertExchangeRate("1e-19"))
        assertNull(invertExchangeRate("0"))
        assertNull(invertExchangeRate("bad"))
    }

    @Test
    fun convertMinorAndMovementsInAvoidDoubleSaturationAndDrift() {
        val rate = ExchangeRate("EUR", "USD", "1.25", "2026-11-01")
        assertEquals(125L, convertMinor(100L, rate))
        // Half away from zero on negative tie (10 * 1.05 = 10.5 -> 11; -10 * 1.05 = -10.5 -> -11)
        val tieRate = ExchangeRate("EUR", "USD", "1.05", "2026-11-01")
        assertEquals(11L, convertMinor(10L, tieRate))
        assertEquals(-11L, convertMinor(-10L, tieRate))
        // Overflow returns null instead of saturating to Long.MAX_VALUE
        val hugeRate = ExchangeRate("EUR", "USD", "1000000000", "2026-11-01")
        assertNull(convertMinor(Long.MAX_VALUE / 2, hugeRate))

        val moved =
            movementsIn(
                currency = "USD",
                movements = mapOf("a-eur" to listOf(AccountMovement("2026-11-02", Long.MAX_VALUE / 2))),
                accountCurrencies = mapOf("a-eur" to "EUR"),
                rates = listOf(hugeRate),
            )
        assertEquals(setOf("EUR"), moved.missingRates)
        assertEquals(emptyMap(), moved.movements)
    }

    @Test
    fun orderCsvParsesThreeDecimalCurrenciesWithoutThousandXInflation() {
        assertEquals(123L, parseOrderAmount("1.234"))
        assertEquals(124L, parseOrderAmount("1.235"))
        assertEquals(-124L, parseOrderAmount("-1.235"))
        assertEquals(123457L, parseOrderAmount("1,234.567"))
        assertEquals(123400L, parseOrderAmount("1,234"))
        assertEquals(123456L, parseOrderAmount("1.234,56 €"))
    }

    @Test
    fun actualCurrenciesIncludesClpZeroDecimalAndMissingCommonCodes() {
        assertEquals(0, ACTUAL_CURRENCIES["CLP"]?.decimalPlaces)
        assertEquals(0, currencyMinorDigits("IRR"))
        assertEquals(0, ACTUAL_CURRENCIES["VND"]?.decimalPlaces)
        assertEquals(2, ACTUAL_CURRENCIES["NZD"]?.decimalPlaces)
        assertEquals(3, ACTUAL_CURRENCIES["KWD"]?.decimalPlaces)
        assertEquals(3, ACTUAL_CURRENCIES["BHD"]?.decimalPlaces)
        assertEquals(3, ACTUAL_CURRENCIES["OMR"]?.decimalPlaces)
        assertEquals(3, ACTUAL_CURRENCIES["JOD"]?.decimalPlaces)
        assertEquals(3, ACTUAL_CURRENCIES["TND"]?.decimalPlaces)
    }
}
