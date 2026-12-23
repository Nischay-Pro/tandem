package app.tandemforactual.ui.core.format

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlainNumberTextTest {
    private val commaDot = DecimalSeparators(decimal = '.', grouping = ',')
    private val dotComma = DecimalSeparators(decimal = ',', grouping = '.')
    private val wide = NumberLimits()
    private val signed = NumberLimits(negative = true)

    private fun pasted(
        text: String,
        separators: DecimalSeparators = commaDot,
        limits: NumberLimits = wide,
    ): String? = (parsePastedNumber(text, separators, limits) as? PastedNumber.Value)?.text

    @Test
    fun wideNumbersKeepEveryDigit() {
        val whole = "123456789012345"
        val fraction = "123456789012345678"
        var text = ""
        whole.forEach { text = text.withDigit(it - '0', wide) ?: error("whole digit refused") }
        assertNull(text.withDigit(1, wide))
        text = text.withPoint(wide).orEmpty()
        fraction.forEach { text = text.withDigit(it - '0', wide) ?: error("fraction digit refused") }
        assertNull(text.withDigit(1, wide))
        assertEquals("$whole.$fraction", text)
        assertEquals("$whole.$fraction", text.canonicalNumber())
    }

    @Test
    fun aLeadingZeroIsReplacedAndAPointStartsAtZero() {
        assertEquals("5", "0".withDigit(5, wide))
        assertEquals("0", "".withDigit(0, wide))
        assertEquals("0", "0".withDigit(0, wide))
        assertEquals("0.", "".withPoint(wide))
        assertEquals("-0.", "-".withPoint(signed))
        assertNull("1.5".withPoint(wide))
        assertNull("1".withPoint(NumberLimits(fractionDigits = 0)))
    }

    @Test
    fun limitsStopTheDigitsAndTheSign() {
        val percent = NumberLimits(integerDigits = 3, fractionDigits = 2)
        assertNull("100".withDigit(1, percent))
        assertNull("1.25".withDigit(1, percent))
        assertNull("5".withSignFlipped(wide))
        assertEquals("-5", "5".withSignFlipped(signed))
        assertEquals("5", "-5".withSignFlipped(signed))
    }

    @Test
    fun deletingEverythingLeavesTheFieldEmptyNotZero() {
        assertEquals("1.2", "1.25".withoutLastCharacter())
        assertEquals("", "5".withoutLastCharacter())
        assertEquals("", "-5".withoutLastCharacter())
        assertNull("".canonicalNumber())
        assertNull("-".canonicalNumber())
        assertEquals("0", "0".canonicalNumber())
        assertEquals("0", "-0.0".canonicalNumber())
        assertEquals("5", "5.".canonicalNumber())
    }

    @Test
    fun pastedTextIsReadByTheBudgetsNumberFormat() {
        assertEquals("1234.56", pasted("1,234.56"))
        assertEquals("1234.56", pasted("1.234,56", dotComma))
        assertEquals("1234", pasted("1,234"))
        assertEquals("1.234", pasted("1,234", dotComma))
        assertEquals("0.5", pasted(".5"))
        assertEquals("12", pasted("  12 "))
        assertEquals("0.12345678", pasted("0.12345678"))
    }

    @Test
    fun pastedTextInTheWrongFormatIsRefusedNeverMisread() {
        assertNull(pasted("1.234,56"))
        assertNull(pasted("1,234.56", dotComma))
        assertNull(pasted("1,23"))
        assertNull(pasted("12,34,56"))
        assertNull(pasted("1.2.3"))
        assertNull(pasted("abc"))
        assertNull(pasted(""))
        assertNull(pasted("-5"))
        assertNull(pasted("5%"))
        assertEquals("-5", pasted("−5", limits = signed))
        assertNull(pasted("1234", limits = NumberLimits(integerDigits = 3)))
        assertNull(pasted("1.234", limits = NumberLimits(fractionDigits = 2)))
    }

    @Test
    fun theBudgetsFormatShowsTheNumber() {
        assertEquals("1,234.5", "1234.5".formatPlainNumber(commaDot))
        assertEquals("1.234,5", "1234.5".formatPlainNumber(dotComma))
        assertEquals("5,", "5.".formatPlainNumber(dotComma))
        assertEquals("-1,234", "-1234".formatPlainNumber(commaDot))
        assertEquals("2026", "2026".formatPlainNumber(commaDot, grouped = false))
        assertEquals("12,34,567", "1234567".formatPlainNumber(DecimalSeparators('.', ',', 3, 2)))
    }

    @Test
    fun unitsAreExactAndNeverRounded() {
        assertEquals(525L, "5.25".plainNumberToUnits(2))
        assertEquals(500L, "5".plainNumberToUnits(2))
        assertEquals(-5L, "-0.05".plainNumberToUnits(2))
        assertNull("5.255".plainNumberToUnits(2))
        assertNull("".plainNumberToUnits(2))
        assertNull("99999999999999999999".plainNumberToUnits(0))
        assertEquals("5.25", unitsToPlainNumber(525, 2))
        assertEquals("5", unitsToPlainNumber(500, 2))
        assertEquals("-0.05", unitsToPlainNumber(-5, 2))
        assertEquals("7", unitsToPlainNumber(7, 0))
        assertEquals("0.001", unitsToPlainNumber(1, 3))
    }

    @Test
    fun pastedDigitsOfAnyScriptAreStoredAsAsciiDigits() {
        assertEquals("73452154", pasted("٧٣,٤٥٢,١٥٤"))
        assertEquals("1234.5", pasted("१,२३४.५"))
    }

    @Test
    fun bothApostrophesAreTheSameGroupingMark() {
        val apostropheDot = DecimalSeparators(decimal = '.', grouping = '\u2019')
        assertEquals("1234.56", pasted("1\u2019234.56", apostropheDot))
        assertEquals("1234.56", pasted("1'234.56", apostropheDot))
    }

    @Test
    fun aKindWithoutBareGroupingRefusesTextThatMainReadsAsADecimal() {
        val rules = PasteRules(bareGrouping = false)

        fun read(
            text: String,
            separators: DecimalSeparators,
        ) = (parsePastedNumber(text, separators, wide, rules) as? PastedNumber.Value)?.text
        assertNull(read("1.234", dotComma))
        assertNull(read("1,234", commaDot))
        assertEquals("1234.5", read("1,234.5", commaDot))
        assertEquals("1234", read("1234", commaDot))
        assertEquals("1.08", read("1,08", dotComma))
    }

    @Test
    fun aTrailingPercentSignIsDroppedOnlyWhenTheKindTakesIt() {
        val percent = PasteRules(trailingPercent = true)
        assertEquals("5", (parsePastedNumber("5%", commaDot, wide, percent) as? PastedNumber.Value)?.text)
        assertEquals("5", (parsePastedNumber("5 %", commaDot, wide, percent) as? PastedNumber.Value)?.text)
        assertNull((parsePastedNumber("5%%", commaDot, wide, percent) as? PastedNumber.Value)?.text)
    }

    @Test
    fun unitsCanBeRoundedHalfAwayFromZero() {
        assertEquals(123L, "1.234".plainNumberToRoundedUnits(2))
        assertEquals(124L, "1.235".plainNumberToRoundedUnits(2))
        assertEquals(-124L, "-1.235".plainNumberToRoundedUnits(2))
        assertEquals(525L, "5.25".plainNumberToRoundedUnits(2))
        assertEquals(6L, "5.5".plainNumberToRoundedUnits(0))
        assertNull("".plainNumberToRoundedUnits(2))
    }

    @Test
    fun noShapeOfTypingEverReachesAFieldUncanonical() {
        listOf("5." to "5", "-" to null, "-0" to "0", "0.00" to "0", ".5" to "0.5", "-5." to "-5", "" to null).forEach { (typed, stored) ->
            assertEquals(stored, typed.canonicalNumber(), "'$typed'")
        }
    }
}
