package app.tandemforactual.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlySpendingWidgetTest {
    @Test
    fun spendingIsComparedWithLastMonth() {
        val more = spendingComparison(61_000, 52_000, null)
        assertTrue(more, more.endsWith(" more than last month") && "90" in more)
        val less = spendingComparison(40_000, 52_000, null)
        assertTrue(less, less.endsWith(" less than last month") && "120" in less)
        assertEquals("Spent this month", spendingComparison(40_000, 40_000, null))
        assertEquals("Spent this month", spendingComparison(40_000, null, null))
        assertEquals("Spent this month", spendingComparison(null, 52_000, null))
    }
}
