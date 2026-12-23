package app.tandemforactual.ui.design.templates

import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_largest_amount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AmountKindsTest {
    private class Field(
        val kind: NumberKind,
        digits: Int,
        var stored: Long = 0L,
        largest: Long = 1_000_000_000L,
    ) {
        var writes = 0
        val entry = AmountEntryState(keypadVisible = true)
        val target =
            AmountTarget(
                kind,
                digits,
                read = { stored },
                write = {
                    stored = it
                    writes++
                },
                largestAmount = largest,
                largestAmountMessage = { uiText(Res.string.transactions_largest_amount, "max") },
            )
        val keys =
            if (kind.calculates) entry.keypadActions(target) {} else entry.numberKeypadActions(target) {}

        fun type(vararg text: Char) = text.forEach { if (it == '.') keys.onDecimal?.invoke() else keys.onDigit(it - '0') }
    }

    @Test
    fun moneyDigitsAreCentsAndADotSwitchesToDecimals() {
        Field(NumberKind.MONEY, 2).apply {
            type('1', '2', '5')
            assertEquals(125L, stored)
        }
        Field(NumberKind.MONEY, 2).apply {
            type('1', '2', '.', '5')
            assertEquals(1250L, stored)
        }
        Field(NumberKind.MONEY, 0).apply {
            type('1', '2')
            assertEquals(12L, stored)
        }
        Field(NumberKind.MONEY, 3).apply {
            type('1', '.', '2', '5', '7')
            assertEquals(1257L, stored)
        }
    }

    @Test
    fun moneyTakesSums() {
        val field = Field(NumberKind.MONEY, 2)
        field.type('1', '0')
        field.keys.onOperator("+")
        field.type('5', '.', '5')
        field.keys.onEquals()
        assertEquals(1550L, field.stored)
        assertTrue(field.keys.calculates)
    }

    @Test
    fun percentDigitsAreWhatTheySay() {
        Field(NumberKind.PERCENT, 2).apply {
            type('5')
            assertEquals(500L, stored)
        }
        Field(NumberKind.PERCENT, 2).apply {
            type('5', '.', '2', '5')
            assertEquals(525L, stored)
        }
        Field(NumberKind.PERCENT, 2).apply {
            type('.', '5')
            assertEquals(50L, stored)
        }
        Field(NumberKind.PERCENT, 2).apply {
            type('1', '2', '.', '5', '0')
            assertEquals(1250L, stored)
        }
    }

    @Test
    fun percentStopsAtItsDecimalsAndItsLargestValue() {
        val field = Field(NumberKind.PERCENT, 2, largest = 10_000L)
        field.type('5', '.', '2', '5')
        field.type('9')
        assertEquals(525L, field.stored)
        val capped = Field(NumberKind.PERCENT, 2, largest = 10_000L)
        capped.type('1', '0', '0')
        capped.type('1')
        assertEquals(10_000L, capped.stored)
        assertNotNull(capped.entry.amountEntryMessage)
    }

    @Test
    fun percentDeleteRemovesTheLastTypedCharacter() {
        val field = Field(NumberKind.PERCENT, 2)
        field.type('5', '.', '2', '5')
        field.keys.onDelete()
        assertEquals(520L, field.stored)
        field.keys.onDelete()
        assertEquals(500L, field.stored)
        field.keys.onDelete()
        assertEquals(0L, field.stored)
    }

    @Test
    fun aStoredPercentKeepsGrowingFromItsDecimals() {
        val field = Field(NumberKind.PERCENT, 2, stored = 525L)
        field.keys.onDelete()
        assertEquals(520L, field.stored)
        val whole = Field(NumberKind.PERCENT, 2, stored = 500L)
        whole.type('2')
        assertEquals(5_200L, whole.stored)
    }

    @Test
    fun decimalKeepsAsManyPlacesAsTheFieldTakes() {
        val field = Field(NumberKind.DECIMAL, 6)
        field.type('0', '.', '0', '0', '0', '1', '2', '3')
        assertEquals(123L, field.stored)
        field.type('4', '5', '6', '7')
        assertEquals(123L, field.stored)
    }

    @Test
    fun wholeNumbersHaveNoDotAndNoSums() {
        val field = Field(NumberKind.WHOLE, 0)
        assertNull(field.keys.onDecimal)
        assertFalse(field.keys.calculates)
        field.type('2', '0', '2', '6')
        assertEquals(2026L, field.stored)
        field.keys.onDelete()
        assertEquals(202L, field.stored)
    }

    @Test
    fun leavingAFieldWithoutTypingNeverWritesIt() {
        listOf(NumberKind.MONEY, NumberKind.PERCENT, NumberKind.DECIMAL, NumberKind.WHOLE).forEach { kind ->
            val field = Field(kind, if (kind == NumberKind.WHOLE) 0 else 3, stored = 1_2345L)
            field.keys.onDone()
            assertEquals(1_2345L, field.stored)
            assertEquals(0, field.writes)
        }
    }

    @Test
    fun aNumberPadIsOnlyForKindsWithoutSums() {
        val field = Field(NumberKind.MONEY, 2)
        assertFailsWith<IllegalArgumentException> { field.entry.numberKeypadActions(field.target) {} }
    }

    @Test
    fun theNumberPadHasNoSumKeysAtAnyWidth() {
        listOf(120.dp, 220.dp, 304.dp).forEach { width ->
            val keys = keypadLayoutFor(width, hasDecimal = true, calculator = false).flatten().map { it.key }
            assertEquals(listOf("7", "8", "9", "4", "5", "6", "1", "2", "3", ".", "0", "⌫", "done"), keys)
        }
        val noDecimal = keypadLayoutFor(304.dp, hasDecimal = false, calculator = false)
        assertEquals(KeypadCell("0", 2), noDecimal[3].first())
        assertEquals(listOf(KeypadCell("done", 3)), noDecimal.last())
    }

    @Test
    fun typedSumKeysAreIgnoredByAHardwareNumberPad() {
        val field = Field(NumberKind.PERCENT, 2)
        assertFalse(handleAmountKeypadCharacter('+', field.keys))
        assertFalse(handleAmountKeypadCharacter('=', field.keys))
        assertTrue(handleAmountKeypadCharacter('7', field.keys))
        assertEquals(700L, field.stored)
    }
}
