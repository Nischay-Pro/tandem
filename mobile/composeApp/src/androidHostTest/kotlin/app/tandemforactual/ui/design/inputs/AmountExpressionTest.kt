package app.tandemforactual.ui.design.inputs

import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AmountExpressionTest {
    private val operators = setOf("+", "−", "×", "÷")

    private fun sum(text: String): AmountExpression {
        val tokens = text.split(' ').filter { it.isNotEmpty() }
        val operands =
            tokens.filterNot { it in operators }.map { token ->
                if (token.startsWith("=")) AmountOperand.Set(token.drop(1).toLong()) else AmountOperand.Typed(token)
            }
        return AmountExpression(operands, tokens.filter { it in operators })
    }

    private fun evaluate(
        text: String,
        fractionDigits: Int = 2,
    ): Long? = sum(text).evaluate(fractionDigits)

    @Test
    fun withoutADecimalPointDigitsAreCents() {
        assertEquals(345L, evaluate("345"))
        assertEquals(350L, evaluate("100 + 250"))
        assertFalse(sum("100 + 250").decimal)
    }

    @Test
    fun aDecimalPointInAnyNumberMakesEveryNumberAPlainDecimal() {
        assertEquals(321L, evaluate("3 + .21"))
        assertEquals(350L, evaluate("3.5"))
        assertEquals(1_550L, evaluate("12 + 3.5"))
        assertEquals(1_550L, evaluate("3.5 + 12"))
        assertEquals(750L, evaluate("3 + 4 + .5"))
        assertTrue(sum("3 + .21").decimal)
    }

    @Test
    fun aLeadingOrTrailingPointReadsAsZeroWholeOrNoFraction() {
        assertEquals(21L, evaluate(".21"))
        assertEquals(0L, evaluate("."))
        assertEquals(1_200L, evaluate("12."))
        assertEquals(5L, evaluate(".05"))
        assertEquals(0L, AmountExpression(listOf(AmountOperand.Typed(""))).evaluate(2))
    }

    @Test
    fun aSecondPointInOneNumberIsRejected() {
        assertNull(evaluate("1.2.3"))
        assertNull(evaluate("1..2"))
        assertNull(AmountOperand.Typed("1.5").minorUnits(decimal = false, fractionDigits = 2))
        assertNull(AmountOperand.Typed("1a").minorUnits(decimal = true, fractionDigits = 2))
    }

    @Test
    fun multiplyAndDivideWorkOnDecimals() {
        assertEquals(375L, evaluate("2.5 × 1.5"))
        assertEquals(333L, evaluate("10 ÷ 3."))
        assertEquals(667L, evaluate("20. ÷ 3"))
        assertEquals(1_000L, evaluate("4 × 2.5"))
        assertEquals(6L, evaluate("300 × 2"))
        assertNull(evaluate("5. ÷ 0"))
        assertTrue(sum("5. ÷ 0").dividesByZero(2))
        assertFalse(sum("5. + 0").dividesByZero(2))
    }

    @Test
    fun extraFractionDigitsRoundHalfUpToTheCurrencysMinorUnits() {
        assertEquals(124L, evaluate("1.235"))
        assertEquals(123L, evaluate("1.234"))
        assertEquals(200L, evaluate("1.999"))
        assertEquals(4L, evaluate("3.5", fractionDigits = 0))
        assertEquals(3L, evaluate("3.4", fractionDigits = 0))
        assertEquals(345L, evaluate("345", fractionDigits = 0))
        assertEquals(1_235L, evaluate("1.2345", fractionDigits = 3))
        assertEquals(1_500L, evaluate("1.5", fractionDigits = 3))
        assertEquals(345L, evaluate("345", fractionDigits = 3))
        assertNull(evaluate("1", fractionDigits = -1))
        assertNull(evaluate("1", fractionDigits = 10))
    }

    @Test
    fun negativeResultsKeepTheirSign() {
        assertEquals(-200L, evaluate("3. − 5"))
        assertEquals(-200L, evaluate("300 − 500"))
        assertEquals(-100L, evaluate("3. − 5 + 1"))
        assertEquals(-4_000L, evaluate("=-4000"))
    }

    @Test
    fun setAmountsStayInMinorUnitsWhateverTheMode() {
        assertEquals(4_021L, evaluate("=4000 + .21"))
        assertEquals(4_021L, evaluate("=4000 + 21"))
        assertEquals(6_100L, evaluate("=4000 + 21."))
        assertNull(evaluate("=${MAX_TRANSACTION_AMOUNT_MINOR_UNITS + 1}"))
    }

    @Test
    fun amountsPastTheLargestAreRejected() {
        assertEquals(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, evaluate("1000000000"))
        assertNull(evaluate("1000000001"))
        assertNull(evaluate("10000000.01"))
        assertNull(evaluate("100000000 + 1."))
        assertNull(evaluate("99999999999999999999"))
        assertNull(evaluate("1000000000 + 1"))
        assertEquals(1L, evaluate("00000000000000000001"))
        assertNull(AmountOperand.Typed("100000000.").minorUnits(decimal = true, fractionDigits = 9))
    }

    @Test
    fun anEmptySumHasNoResultAndATrailingOperatorIsSkipped() {
        assertNull(AmountExpression().evaluate(2))
        assertEquals(300L, evaluate("3. +"))
        assertTrue(sum("3. +").awaitingOperand)
        assertFalse(sum("3.").awaitingOperand)
    }

    @Test
    fun pendingShowsTheSumBeforeTheNumberBeingTyped() {
        assertNull(sum("3").pending(2))
        assertEquals(3L to "+", sum("3 +").pending(2))
        assertEquals(300L to "+", sum("3 + .2").pending(2))
        assertEquals(700L to "×", sum("3 + 4 × .5").pending(2))
        assertNull(sum("5 ÷ 0 +").pending(2))
    }

    @Test
    fun typingDigitsAndThePoint() {
        assertEquals("3", "".withAmountDigit(3, 2))
        assertEquals("", "0".withAmountDigit(0, 2))
        assertEquals("12", "1".withAmountDigit(2, 2))
        assertEquals(".0", ".".withAmountDigit(0, 2))
        assertEquals("1.25", "1.2".withAmountDigit(5, 2))
        assertNull("1.25".withAmountDigit(9, 2))
        assertEquals(".", "".withDecimalPoint(2))
        assertNull("1.".withDecimalPoint(2))
        assertNull("1".withDecimalPoint(0))
        assertEquals("", AmountOperand.Set(0).typedText())
        assertEquals("4000", AmountOperand.Set(-4000).typedText())
        assertEquals(".2", AmountOperand.Typed(".2").typedText())
    }

    @Test
    fun replacingTheLastNumber() {
        val typed = AmountOperand.Typed("5")
        assertEquals(sum("5"), AmountExpression().withLastOperand(typed))
        assertEquals(sum("3 + 5"), sum("3 +").withLastOperand(typed))
        assertEquals(sum("3 + 5"), sum("3 + 4").withLastOperand(typed))
    }

    @Test
    fun theSumSurvivesEncoding() {
        listOf(
            AmountExpression(),
            sum("=4000 + .21"),
            sum("3 + "),
            sum("12 × 3.5 − ."),
            AmountExpression(listOf(AmountOperand.Typed(""))),
        ).forEach { expression ->
            assertEquals(expression, decodeAmountExpression(expression.encoded()))
        }
        assertEquals(sum("=0"), decodeAmountExpression("sx"))
        assertEquals(sum("=1 +").withLastOperand(AmountOperand.Typed("")), decodeAmountExpression("s1 + "))
    }
}
