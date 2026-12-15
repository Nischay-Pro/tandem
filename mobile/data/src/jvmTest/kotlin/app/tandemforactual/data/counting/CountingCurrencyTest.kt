package app.tandemforactual.data.counting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CountingCurrencyTest {
    private val currency =
        CountingCurrency(
            "USD",
            listOf(
                rate("EUR", "USD", "1.10", "2026-01-01"),
                rate("EUR", "USD", "1.20", "2026-06-01"),
                rate("USD", "GBP", "0.5", "2026-01-01"),
            ),
        )

    @Test
    fun theBudgetCurrencyNeedsNoRate() {
        assertEquals(1_000, currency.convert(1_000, null, "2026-12-01"))
        assertEquals(1_000, currency.convert(1_000, "USD", "2026-12-01"))
    }

    @Test
    fun aForeignAmountUsesTheRateOnOrBeforeItsDate() {
        assertEquals(1_100, currency.convert(1_000, "EUR", "2026-03-01"))
        assertEquals(1_200, currency.convert(1_000, "EUR", "2026-12-01"))
        assertEquals(2_000, currency.convert(1_000, "GBP", "2026-12-01"))
    }

    @Test
    fun aMissingRateGivesNoAmount() {
        assertNull(currency.convert(1_000, "JPY", "2026-12-01"))
    }

    @Test
    fun aTotalKeepsWhatItCouldNotConvert() {
        val total = currency.total(listOf(100L to null, 1_000L to "EUR", 300L to "JPY", 200L to "JPY", 5L to "USD"), "2026-12-01")
        assertEquals(CountedMoney(1_305, mapOf("JPY" to 500L), approximate = true), total)
        assertFalse(total.complete)
    }

    @Test
    fun aTotalInTheBudgetCurrencyIsExact() {
        val total = currency.total(listOf(100L to null, 5L to "USD"), "2026-12-01")
        assertEquals(CountedMoney(105, emptyMap(), approximate = false), total)
        assertTrue(total.complete)
    }
}
