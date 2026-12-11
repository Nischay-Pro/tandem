package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ForeignAmountsTest {
    @Test
    fun knowsEachCurrencysMinorUnits() {
        assertEquals(0, currencyMinorDigits(" jpy "))
        assertEquals(0, currencyMinorDigits("KRW"))
        assertEquals(3, currencyMinorDigits("KWD"))
        assertEquals(4, currencyMinorDigits("CLF"))
        assertEquals(2, currencyMinorDigits("EUR"))
        assertEquals(2, currencyMinorDigits("XYZ"))
    }

    @Test
    fun readsRatesAsPlainDecimalsWithTenSignificantDigits() {
        assertEquals("1.085", exchangeRate("1.0850"))
        assertEquals("1.25", exchangeRate(" 1,25 "))
        assertEquals("5", exchangeRate("5."))
        assertEquals("0.5", exchangeRate(".5"))
        assertEquals("0.00001234567892", exchangeRate("0.000012345678919"))
        assertEquals("1.234567891", exchangeRate("1.2345678914"))
        assertEquals("10", exchangeRate("9.99999999999"))
        assertEquals("0.000012", exchangeRate("1.2e-5"))
        assertEquals("1000", exchangeRate("1E3"))
        assertEquals("1234567890000", exchangeRate("1234567890123"))
        assertNull(exchangeRate("0"))
        assertNull(exchangeRate("0.000"))
        assertNull(exchangeRate(""))
        assertNull(exchangeRate("."))
        assertNull(exchangeRate("-1"))
        assertNull(exchangeRate("1.2.3"))
        assertNull(exchangeRate("abc"))
        assertNull(exchangeRate("1e999"))
        assertNull(exchangeRate("1".repeat(41)))
    }

    @Test
    fun convertsExactlyAndRoundsToTheTargetCurrencysMinorUnits() {
        assertEquals(4_590L, convertAtRate(4_250, 2, "1.08", 2))
        assertEquals(670L, convertAtRate(1_000, 0, "0.0067", 2))
        assertEquals(827L, convertAtRate(1_234, 0, "0.0067", 2))
        assertEquals(406L, convertAtRate(1_250, 3, "3.25", 2))
        assertEquals(3_075L, convertAtRate(1_000, 2, "0.3075", 3))
        assertEquals(15L, convertAtRate(1_000, 2, "1.45", 0))
        assertEquals(50_000L, convertAtRate(5, 0, "100", 2))
        assertEquals(-3L, convertAtRate(-5, 2, "0.5", 2))
        assertEquals(0L, convertAtRate(1, 2, "0.1", 2))
        assertEquals(0L, convertAtRate(0, 2, "1.08", 2))
        assertEquals(1_000_000_000_000_000_000L, convertAtRate(1, 0, "1e18", 0))
        assertNull(convertAtRate(Long.MAX_VALUE, 2, "10", 2))
        assertNull(convertAtRate(Long.MIN_VALUE, 2, "1", 2))
        assertNull(convertAtRate(100, 2, "nope", 2))
        assertNull(convertAtRate(1, 0, "1e40", 0))
    }

    @Test
    fun derivesTheRateFromTheAmountCharged() {
        assertEquals("1.082352941", rateFromCharged(4_250, 2, 4_600, 2))
        assertEquals("0.0067", rateFromCharged(1_000, 0, 670, 2))
        assertEquals("0.6666666667", rateFromCharged(3, 2, 2, 2))
        assertEquals("0.3075", rateFromCharged(1_000, 2, 3_075, 3))
        assertEquals("2", rateFromCharged(5, 2, 10, 2))
        assertEquals("333333333300000", rateFromCharged(3, 2, 1_000_000_000_000_000, 2))
        assertEquals(4_600L, convertAtRate(4_250, 2, rateFromCharged(4_250, 2, 4_600, 2)!!, 2))
        assertNull(rateFromCharged(0, 2, 100, 2))
        assertNull(rateFromCharged(100, 2, 0, 2))
        assertNull(rateFromCharged(Long.MAX_VALUE, 2, 100, 2))
    }

    @Test
    fun writesTheForeignAmountIntoNotesAndReadsItBack() {
        val euros = ForeignAmountNote("EUR", 4_250, "1.0853", "USD")
        assertEquals("[FX EUR 42.50 @ 1.0853 USD]", euros.text())
        assertEquals("[FX JPY 1500 @ 0.0067 USD]", ForeignAmountNote("JPY", 1_500, "0.0067", "USD").text())
        assertEquals("[FX KWD 0.005 @ 3.25 USD]", ForeignAmountNote("KWD", 5, "3.25", "USD").text())

        val notes = notesWithForeignAmount("Dinner in Paris", euros)
        assertEquals("Dinner in Paris [FX EUR 42.50 @ 1.0853 USD]", notes)
        assertEquals(euros, parseForeignAmountNote(notes))
        assertEquals("Dinner in Paris", notesWithoutForeignAmount(notes))
        assertEquals(euros.text(), notesWithForeignAmount("", euros))
        assertEquals("Dinner in Paris", notesWithForeignAmount(notes, null))
        assertEquals("Tip ", notesWithoutForeignAmount(notesWithForeignAmount("Tip ", euros)))
        assertEquals("a b", notesWithoutForeignAmount("a [FX EUR 1.00 @ 1 USD] b"))

        val replaced = notesWithForeignAmount(notes, ForeignAmountNote("GBP", 100, "1.27", "USD"))
        assertEquals("Dinner in Paris [FX GBP 1.00 @ 1.27 USD]", replaced)
        for (note in listOf(euros, ForeignAmountNote("JPY", 1_500, "0.0067", "USD"), ForeignAmountNote("KWD", 5, "3.25", "USD"))) {
            assertEquals(note, parseForeignAmountNote(notesWithForeignAmount("x", note)))
        }
    }

    @Test
    fun readsOnlyForeignAmountsItCanTrust() {
        assertEquals(ForeignAmountNote("EUR", 4_250, "1.08", "USD"), parseForeignAmountNote("[FX EUR 42.5 @ 1.0800 USD]"))
        assertEquals(
            ForeignAmountNote("GBP", 200, "1.3", "USD"),
            parseForeignAmountNote("[FX EUR 1.00 @ 1.1 USD] then [FX GBP 2.00 @ 1.3 USD]"),
        )
        assertNull(parseForeignAmountNote("Dinner"))
        assertNull(parseForeignAmountNote("[FX JPY 12.5 @ 0.0067 USD]"))
        assertNull(parseForeignAmountNote("[FX EUR 1.00 @ 0 USD]"))
        assertNull(parseForeignAmountNote("[FX EUR 1.00 @ 1.08]"))
        assertNull(parseForeignAmountNote("[FX EUR 99999999999999999999 @ 1 USD]"))
    }

    @Test
    fun hidesForeignAmountsInNotes() {
        assertEquals(
            "Dinner [FX EUR ••• @ 1.0853 USD]",
            notesWithForeignAmountHidden("Dinner [FX EUR 42.50 @ 1.0853 USD]", "•••"),
        )
        assertEquals("[FX JPY ••• @ 0.0067 USD]", notesWithForeignAmountHidden("[FX JPY 1500 @ 0.0067 USD]", "•••"))
        assertEquals("Dinner", notesWithForeignAmountHidden("Dinner", "•••"))
        assertEquals(
            "Dinner [FX EUR ••• @ 1.08 USD + ••• Foreign transaction fee · 3%]",
            notesWithForeignAmountHidden("Dinner [FX EUR 42.50 @ 1.08 USD + 1.38 Foreign transaction fee · 3%]", "•••"),
        )
        assertEquals("[FX EUR ••• @ 1.08 USD + •••]", notesWithForeignAmountHidden("[FX EUR 42.50 @ 1.08 USD + 1.38]", "•••"))
    }

    @Test
    fun keepsTheForeignTransactionFeeAndItsLabelInTheNote() {
        val note = ForeignAmountNote("EUR", 4_250, "1.08", "USD", 138, "Foreign transaction fee · 3%")
        assertEquals("[FX EUR 42.50 @ 1.08 USD + 1.38 Foreign transaction fee · 3%]", note.text())
        assertEquals(note, parseForeignAmountNote("Dinner ${note.text()}"))

        val unnamed = note.copy(feeLabel = "  ")
        assertEquals("[FX EUR 42.50 @ 1.08 USD + 1.38]", unnamed.text())
        assertEquals(unnamed.copy(feeLabel = ""), parseForeignAmountNote(unnamed.text()))

        val bracketed = note.copy(feeLabel = "Bank [Visa]\ncharge")
        assertEquals("[FX EUR 42.50 @ 1.08 USD + 1.38 Bank (Visa) charge]", bracketed.text())
        assertEquals("Bank (Visa) charge", parseForeignAmountNote(bracketed.text())?.feeLabel)

        assertEquals("[FX EUR 42.50 @ 1.08 USD]", note.copy(feeMinor = 0).text())
        assertEquals(0L, parseForeignAmountNote("[FX EUR 42.50 @ 1.08 USD]")?.feeMinor)
        assertEquals("Dinner ${note.text()}", notesWithForeignAmount("Dinner [FX EUR 1.00 @ 1 USD + 0.03 Old]", note))
        assertNull(parseForeignAmountNote("[FX EUR 42.50 @ 1.08 USD + 1.385 Fee]"))
        assertNull(parseForeignAmountNote("[FX EUR 42.50 @ 1.08 USD + 99999999999999999999 Fee]"))
    }
}
