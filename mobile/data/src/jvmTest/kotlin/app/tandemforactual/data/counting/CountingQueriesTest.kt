package app.tandemforactual.data.counting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CountingQueriesTest {
    private val rows =
        listOf(
            tx("food", -500, "food", date = "2026-11-20"),
            tx("pay", 9_000, "salary"),
            tx("gift", 300),
            tx("cash", -200),
            tx("move", -1_000, transfer = "savings", date = "2026-10-01"),
            tx("parent", -700, parent = true, date = "2026-10-02"),
            tx("brokerage", -400, "food", "brokerage", "2026-09-01"),
            tx("starting", 50_000, "starting"),
            tx("gone", -100, "gone"),
            tx("yen", -800, "food", "yen"),
        )
    private val book = book(rows, DEFAULT_ACCOUNTS + account("yen", currency = "JPY"))

    @Test
    fun kindsAreHowEachRowCountsWhateverItsCurrency() {
        assertEquals(
            mapOf(
                "food" to FlowKind.SPENDING,
                "pay" to FlowKind.INCOME,
                "gift" to FlowKind.UNCATEGORIZED_IN,
                "cash" to FlowKind.UNCATEGORIZED_OUT,
                "yen" to FlowKind.SPENDING,
            ),
            book.flowKinds(CountingOptions()),
        )
    }

    @Test
    fun theFirstFlowDateSkipsRowsThatNeverCount() {
        assertEquals("2026-11-20", book.firstFlowDate())
        assertNull(book(listOf(tx("move", -1_000, transfer = "savings"))).firstFlowDate())
    }

    @Test
    fun rowsOfCountsOnlyTheNamedRowsOnAnyDay() {
        val counted = book.rowsOf(setOf("food", "cash", "yen", "move"), USD, CountingOptions())
        assertEquals(listOf("food", "cash"), counted.rows.map { it.transaction.id })
        assertEquals(mapOf("JPY" to -800L), counted.unconverted)
        assertEquals(UncategorizedOutflow(1, 200), counted.uncategorizedOutflow())
        assertEquals(emptyMap(), book.rowsOf(setOf("food"), USD, CountingOptions()).unconverted)
    }
}
