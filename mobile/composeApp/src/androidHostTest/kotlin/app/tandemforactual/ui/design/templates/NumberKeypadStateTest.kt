package app.tandemforactual.ui.design.templates

import app.tandemforactual.ui.core.format.DecimalSeparators
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NumberKeypadStateTest {
    private val separators = DecimalSeparators(decimal = '.', grouping = ',')

    private class Field(
        val keypad: NumberKeypadState,
        val id: String,
        val spec: NumberFieldSpec,
        var value: String? = null,
        val top: Float = 0f,
    ) {
        var writes = 0

        init {
            register()
        }

        fun register(): Unit =
            keypad.register(
                id,
                NumberClient(
                    spec,
                    value,
                    DecimalSeparators(decimal = '.', grouping = ','),
                    {
                        value = it
                        writes++
                        register()
                    },
                ) { top },
            )

        fun keys(): AmountKeypadActions {
            keypad.open(id)
            return keypad.actionsFor(keypad.active!!)
        }
    }

    private fun field(
        spec: NumberFieldSpec,
        value: String? = null,
        keypad: NumberKeypadState = NumberKeypadState(),
    ) = Field(keypad, "f", spec, value)

    private fun AmountKeypadActions.type(vararg keys: Char) = keys.forEach { if (it == '.') onDecimal?.invoke() else onDigit(it - '0') }

    @Test
    fun percentDigitsAreWhatTheySay() {
        val field = field(NumberFieldSpec(NumberKind.PERCENT, fractionDigits = 2, integerDigits = 3, unit = "%"))
        val keys = field.keys()
        keys.type('5')
        assertEquals("5", field.value)
        keys.type('.', '2', '5')
        assertEquals("5.25", field.value)
        keys.type('9')
        assertEquals("5.25", field.value)
        assertFalse(keys.calculates)
    }

    @Test
    fun emptyAndZeroAreDifferentForEveryKind() {
        NumberKind.entries.forEach { kind ->
            val field = field(NumberFieldSpec(kind, fractionDigits = if (kind == NumberKind.WHOLE) 0 else 2))
            val keys = field.keys()
            keys.type('0')
            assertEquals("0", field.value, "$kind typed zero")
            keys.onDelete()
            assertNull(field.value, "$kind emptied")
        }
    }

    @Test
    fun openingAndLeavingWritesNothing() {
        NumberKind.entries.forEach { kind ->
            val field = field(NumberFieldSpec(kind, fractionDigits = if (kind == NumberKind.WHOLE) 0 else 3), "12.3456789")
            field.keys().onDone()
            assertEquals("12.3456789", field.value)
            assertEquals(0, field.writes, "$kind")
        }
    }

    @Test
    fun aSelectedValueIsReplacedByTheFirstDigit() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 4), "5.25")
        val keys = field.keys()
        keys.type('7')
        assertEquals("7", field.value)
        keys.type('1')
        assertEquals("71", field.value)
    }

    @Test
    fun wholeNumbersHaveNoPointAndNoSums() {
        val field = field(NumberFieldSpec(NumberKind.WHOLE, fractionDigits = 0, grouped = false))
        val keys = field.keys()
        assertNull(keys.onDecimal)
        assertFalse(keys.calculates)
        keys.type('2', '0', '2', '6')
        assertEquals("2026", field.value)
    }

    @Test
    fun aCryptoAmountHoldsEighteenDecimalsExactly() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 18))
        val keys = field.keys()
        keys.type('1', '2', '3', '4', '5', '6', '7', '8', '9', '0', '1', '2', '3', '4', '5', '.')
        "123456789012345678".forEach { keys.onDigit(it - '0') }
        assertEquals("123456789012345.123456789012345678", field.value)
    }

    @Test
    fun onlyFieldsThatTakeNegativesGetASignKey() {
        assertNull(field(NumberFieldSpec(NumberKind.DECIMAL, 2)).keys().onSign)
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, 2, negative = true))
        val keys = field.keys()
        keys.type('5')
        keys.onSign?.invoke()
        assertEquals("-5", field.value)
        keys.onSign?.invoke()
        assertEquals("5", field.value)
    }

    @Test
    fun moneyDigitsAreMinorUnitsAndADotMakesDecimals() {
        val spec = NumberFieldSpec(NumberKind.MONEY, fractionDigits = 2)
        val cents = field(spec)
        cents.keys().type('1', '2', '5')
        assertEquals("1.25", cents.value)
        val decimals = field(spec)
        decimals.keys().type('1', '2', '.', '5')
        assertEquals("12.5", decimals.value)
        val yen = field(NumberFieldSpec(NumberKind.MONEY, fractionDigits = 0))
        val yenKeys = yen.keys()
        assertNull(yenKeys.onDecimal)
        yenKeys.type('1', '5', '0', '0')
        assertEquals("1500", yen.value)
    }

    @Test
    fun moneyTakesSumsAndEmptiesWhenDeleted() {
        val field = field(NumberFieldSpec(NumberKind.MONEY, fractionDigits = 2))
        val keys = field.keys()
        keys.type('1', '0', '0')
        keys.onOperator("+")
        keys.type('2', '5', '0')
        keys.onEquals()
        assertEquals("3.5", field.value)
        assertTrue(keys.calculates)
        keys.onClear?.invoke()
        assertNull(field.value)
    }

    @Test
    fun nextWalksDownTheFieldsAndClosesAfterTheLast() {
        val keypad = NumberKeypadState()
        val spec = NumberFieldSpec(NumberKind.WHOLE, 0)
        val first = Field(keypad, "a", spec, top = 10f)
        val second = Field(keypad, "b", spec, top = 20f)
        keypad.open("a")
        assertTrue(keypad.hasNext)
        keypad.next()
        assertEquals("b", keypad.activeId)
        assertFalse(keypad.hasNext)
        keypad.next()
        assertNull(keypad.activeId)
        assertEquals(0, first.writes + second.writes)
    }

    @Test
    fun pastingReadsTheBudgetsFormatAndRefusesTheRest() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 8))
        field.keys()
        field.keypad.paste("f", "1,234.5")
        assertEquals("1234.5", field.value)
        field.keypad.paste("f", "1.234,5")
        assertEquals("1234.5", field.value)
        assertNotNull(field.keypad.message)
    }

    @Test
    fun aLargestValueRefusesWhatWouldPassIt() {
        val field = field(NumberFieldSpec(NumberKind.PERCENT, fractionDigits = 2, largestUnits = 10_000L))
        val keys = field.keys()
        keys.type('1', '0', '0')
        keys.type('1')
        assertEquals("100", field.value)
        assertNotNull(field.keypad.message)
    }
}
