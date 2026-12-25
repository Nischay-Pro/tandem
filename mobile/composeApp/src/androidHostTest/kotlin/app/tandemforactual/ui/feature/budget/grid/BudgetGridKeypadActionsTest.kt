package app.tandemforactual.ui.feature.budget.grid

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BudgetGridKeypadActionsTest {
    private val written = mutableListOf<GridWrite>()
    private val groceries = GridKey("groceries", "2026-12")
    private val rent = GridKey("rent", "2026-12")
    private val budgets = mutableMapOf(groceries to 45_000L, rent to 150_000L)

    private fun io(decimals: Boolean = true) =
        object : BudgetGridIo {
            override val editable = true

            override fun format(amountMinor: Long): String =
                if (decimals) BigDecimal.valueOf(amountMinor, 2).toPlainString() else (amountMinor / 100).toString()

            override fun parse(text: String): Long? = text.toBigDecimalOrNull()?.movePointRight(2)?.toLong()

            override fun write(writes: List<GridWrite>) {
                written += writes
                writes.forEach { budgets[GridKey(it.categoryId, it.monthId)] = it.amountMinor }
            }

            override fun showMonth(monthId: String) = Unit

            override fun copy(text: String) = Unit

            override fun paste(): String? = null
        }

    private val data =
        BudgetGridData(listOf("groceries", "rent"), listOf("2026-12"), "2026-11", null, null) { key ->
            budgets[key]?.let { GridAmounts(it, 0, it) }
        }

    private fun open(
        key: GridKey,
        io: BudgetGridIo = io(),
    ): Pair<BudgetGridState, AmountKeypadActionsHandle> {
        val grid = BudgetGridState()
        grid.focusOn(key)
        grid.startEditing(data, io, null)
        return grid to AmountKeypadActionsHandle(grid, io)
    }

    private inner class AmountKeypadActionsHandle(
        val grid: BudgetGridState,
        val io: BudgetGridIo,
    ) {
        val actions get() = grid.amountActions(data, io)
    }

    @Test
    fun theFirstDigitReplacesTheSelectedAmountAndTheNextOnesAddToIt() {
        val (grid, handle) = open(groceries)

        handle.actions.onDigit(5)
        handle.actions.onDigit(2)

        assertEquals("52", grid.draft.text)
    }

    @Test
    fun theDecimalMarkIsAddedOnceAndStartsWithZeroOnAnEmptyAmount() {
        val (grid, handle) = open(groceries)
        val decimal = assertNotNull(handle.actions.onDecimal)

        decimal()
        handle.actions.onDigit(5)
        decimal()

        assertEquals("0.5", grid.draft.text)
    }

    @Test
    fun aCurrencyWithoutDecimalsHasNoDecimalKey() {
        val (_, handle) = open(groceries, io(decimals = false))

        assertNull(handle.actions.onDecimal)
    }

    @Test
    fun sumsAreTypedWithOperatorsAndEvaluatedByEquals() {
        val (grid, handle) = open(groceries)

        handle.actions.onDigit(1)
        handle.actions.onDigit(2)
        handle.actions.onDigit(0)
        handle.actions.onOperator("+")
        handle.actions.onOperator("−")
        handle.actions.onDigit(2)
        handle.actions.onDigit(0)
        assertEquals("120−20", grid.draft.text)
        handle.actions.onEquals()

        assertEquals("100.00", grid.draft.text)
        assertFalse(grid.draftInvalid)
    }

    @Test
    fun aSumThatDoesNotAddUpTurnsTheFieldInvalid() {
        val (grid, handle) = open(groceries)

        handle.actions.onDigit(9)
        handle.actions.onOperator("÷")
        handle.actions.onEquals()

        assertTrue(grid.draftInvalid)
    }

    @Test
    fun deleteDropsTheLastCharacterAndClearEmptiesTheAmount() {
        val (grid, handle) = open(groceries)
        handle.actions.onDigit(7)
        handle.actions.onDigit(8)

        handle.actions.onDelete()
        assertEquals("7", grid.draft.text)
        assertNotNull(handle.actions.onClear)()
        assertEquals("", grid.draft.text)
    }

    @Test
    fun deleteOnTheSelectedAmountEmptiesIt() {
        val (grid, handle) = open(groceries)

        handle.actions.onDelete()

        assertEquals("", grid.draft.text)
    }

    @Test
    fun theNextKeySavesTheAmountAndOpensTheCellBelow() {
        val (grid, handle) = open(groceries)
        assertTrue(handle.actions.hasNext)
        handle.actions.onDigit(4)
        handle.actions.onDigit(8)
        handle.actions.onDigit(0)

        handle.actions.onDone()

        assertEquals(listOf(GridWrite("groceries", "2026-12", 48_000L)), written)
        assertEquals(rent, grid.focus)
        assertTrue(grid.editing)
        assertEquals("1500.00", grid.draft.text)
    }

    @Test
    fun theLastCellInTheColumnHasNoNextAndDoneSavesIt() {
        val (grid, handle) = open(rent)
        assertFalse(handle.actions.hasNext)
        handle.actions.onDigit(9)

        handle.actions.onDone()

        assertEquals(listOf(GridWrite("rent", "2026-12", 900L)), written)
        assertFalse(grid.editing)
    }
}
