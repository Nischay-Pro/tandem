package app.tandemforactual.ui.design.money

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.em
import app.tandemforactual.ui.design.theme.TABULAR_NUMERALS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AmountTextFormattingTest {
    private fun fractionSpans(value: AnnotatedString) = value.spanStyles.filter { it.item.fontSize == 0.75.em }

    @Test
    fun stylesFractionDigitsForEveryAmountInOneLine() {
        val result = amountAnnotatedString("$1,234.56 · -$25.19")

        assertEquals("$1,234.56 · -$25.19", result.text)
        assertEquals(listOf(7 to 9, 17 to 19), fractionSpans(result).map { it.start to it.end })
    }

    @Test
    fun supportsLocaleDecimalCommaAndConfiguredFractionLength() {
        val result = amountAnnotatedString("1.234,567 €", fractionDigits = 3)

        assertEquals("1.234,567 €", result.text)
        assertEquals(listOf(6 to 9), fractionSpans(result).map { it.start to it.end })
    }

    @Test
    fun leavesWholeNumberAndHiddenFractionsUnstyled() {
        assertTrue(fractionSpans(amountAnnotatedString("$1,234")).isEmpty())
        assertTrue(fractionSpans(amountAnnotatedString("$1,234.56", fractionDigits = 0)).isEmpty())
    }

    @Test
    fun everyAmountAsksForTabularFiguresAcrossTheWholeText() {
        listOf(amountAnnotatedString("$1,234.56"), amountAnnotatedString("$1,234", fractionDigits = 0)).forEach { result ->
            val tabular = result.spanStyles.single { it.item.fontFeatureSettings == TABULAR_NUMERALS }
            assertEquals(0 to result.text.length, tabular.start to tabular.end)
        }
    }
}
