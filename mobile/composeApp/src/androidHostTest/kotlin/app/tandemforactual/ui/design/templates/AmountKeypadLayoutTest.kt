package app.tandemforactual.ui.design.templates

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AmountKeypadLayoutTest {
    private val variants =
        mapOf(
            "money" to keypadGrid(),
            "numbers" to keypadGrid(calculator = false),
            "signed" to keypadGrid(calculator = false, signed = true),
        )

    private fun KeypadCell.covers(
        row: Int,
        column: Int,
    ) = row in this.row until this.row + rows && column in this.column until this.column + columns

    @Test
    fun everyDigitIsInTheSamePlaceInEveryVariant() {
        val places = variants.values.map { grid -> grid.filter { it.key in "0123456789" }.associate { it.key to (it.row to it.column) } }
        assertEquals(1, places.toSet().size)
        assertEquals(10, places.first().size)
        assertEquals(mapOf("7" to (0 to 0), "8" to (0 to 1), "9" to (0 to 2), "0" to (3 to 0)), places.first().filterKeys { it in "7890" })
    }

    @Test
    fun everyGridFillsFiveColumnsByFourRowsWithNoGapOrOverlap() {
        variants.forEach { (name, grid) ->
            repeat(KEYPAD_ROWS) { row ->
                repeat(KEYPAD_COLUMNS) { column ->
                    assertEquals(1, grid.count { it.covers(row, column) }, "$name has one key at row $row column $column")
                }
            }
        }
    }

    @Test
    fun keysAreReadAcrossAndDownWithEachOneOnce() {
        variants.forEach { (name, grid) ->
            assertEquals(grid.sortedWith(compareBy({ it.row }, { it.column })), grid, name)
            assertEquals(grid.size, grid.map { it.key }.toSet().size, name)
        }
    }

    @Test
    fun theRightHandKeysFollowTheKindOfNumber() {
        val money = variants.getValue("money").associateBy { it.key }
        assertEquals(KeypadCell("⌫", 0, 4), money.getValue("⌫"))
        assertEquals(KeypadCell("done", 2, 4, rows = 2), money.getValue("done"))
        assertEquals(KeypadCell("0", 3, 0, columns = 2), money.getValue("0"))
        val numbers = variants.getValue("numbers").associateBy { it.key }
        assertEquals(KeypadCell("⌫", 0, 3, columns = 2), numbers.getValue("⌫"))
        assertEquals(KeypadCell("done", 1, 3, rows = 3, columns = 2), numbers.getValue("done"))
        val signed = variants.getValue("signed").associateBy { it.key }
        assertEquals(KeypadCell("±", 1, 3, columns = 2), signed.getValue("±"))
        assertEquals(KeypadCell("done", 2, 3, rows = 2, columns = 2), signed.getValue("done"))
        assertFalse(variants.getValue("numbers").any { it.key in "÷×−+=±" })
    }

    @Test
    fun withoutADecimalKeyZeroTakesThreeColumnsAndTheGridStaysFull() {
        listOf(keypadGrid(hasDecimal = false), keypadGrid(hasDecimal = false, calculator = false)).forEach { grid ->
            assertFalse(grid.any { it.key == "." })
            assertEquals(KeypadCell("0", 3, 0, columns = 3), grid.first { it.key == "0" })
            repeat(KEYPAD_ROWS) { row ->
                repeat(KEYPAD_COLUMNS) { column -> assertTrue(grid.count { it.covers(row, column) } == 1) }
            }
        }
    }
}
