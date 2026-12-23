package app.tandemforactual.ui.design.templates

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class AmountKeypadLayoutTest {
    private fun widthsOf(rows: List<List<KeypadCell>>) = rows.map { row -> row.sumOf { it.span } }.toSet()

    private fun keysOf(rows: List<List<KeypadCell>>) = rows.flatten().map { it.key }

    @Test
    fun theKeypadDropsColumnsSoEveryKeyKeepsItsTouchSize() {
        assertEquals(setOf(6), widthsOf(keypadLayoutFor(304.dp)))
        assertEquals(setOf(5), widthsOf(keypadLayoutFor(264.dp)))
        assertEquals(setOf(4), widthsOf(keypadLayoutFor(220.dp)))
        assertEquals(setOf(4), widthsOf(keypadLayoutFor(120.dp)))
    }

    @Test
    fun everyGridIsFullAndHasEveryKeyOnce() {
        listOf(304.dp, 264.dp, 220.dp).map(::keypadLayoutFor).forEach { rows ->
            assertEquals(1, widthsOf(rows).size)
            assertEquals(18, keysOf(rows).size)
            assertEquals(18, keysOf(rows).toSet().size)
        }
        assertEquals(
            listOf(KeypadCell("=", 2), KeypadCell("done", 2)),
            keypadLayoutFor(220.dp).last(),
        )
        assertEquals(listOf("7", "8", "9", "÷"), keypadLayoutFor(220.dp).first().map { it.key })
    }

    @Test
    fun withoutADecimalKeyTheKeyBesideItTakesItsCell() {
        listOf(304.dp, 264.dp, 220.dp).map { keypadLayoutFor(it, hasDecimal = false) }.forEach { rows ->
            assertEquals(1, widthsOf(rows).size)
            assertEquals(17, keysOf(rows).toSet().size)
            assertEquals(false, "." in keysOf(rows))
        }
        assertEquals(KeypadCell("0", 2), keypadLayoutFor(304.dp, hasDecimal = false).last()[3])
        assertEquals(KeypadCell("0", 2), keypadLayoutFor(264.dp, hasDecimal = false).last().first())
        assertEquals(
            listOf(KeypadCell("0", 2), KeypadCell("⌫", 1), KeypadCell("+", 1)),
            keypadLayoutFor(220.dp, hasDecimal = false)[3],
        )
        listOf(304.dp, 264.dp, 220.dp).forEach { width ->
            val widened = keypadLayoutFor(width, hasDecimal = false).flatten().filter { it.span > 1 && it.key != "=" && it.key != "done" }
            assertEquals(listOf(KeypadCell("0", 2)), widened)
        }
    }

    @Test
    fun aNumberPadHasNoSumKeysAtAnyWidth() {
        listOf(120.dp, 220.dp, 304.dp).forEach { width ->
            val keys = keysOf(keypadLayoutFor(width, calculator = false))
            assertEquals(listOf("7", "8", "9", "4", "5", "6", "1", "2", "3", ".", "0", "⌫", "done"), keys)
        }
        val noDecimal = keypadLayoutFor(304.dp, hasDecimal = false, calculator = false)
        assertEquals(KeypadCell("0", 2), noDecimal[3].first())
        assertEquals(listOf(KeypadCell("done", 3)), noDecimal.last())
    }

    @Test
    fun aSignKeyIsOnlyOnThePadOfAFieldThatTakesNegatives() {
        assertEquals(false, "±" in keysOf(keypadLayoutFor(304.dp, calculator = false)))
        val signed = keypadLayoutFor(304.dp, calculator = false, signed = true)
        assertEquals(listOf(KeypadCell("±", 1), KeypadCell("done", 2)), signed.last())
    }
}
