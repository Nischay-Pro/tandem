package app.tandemforactual.android

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MonthlySpendingWidgetTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun spendingIsComparedWithLastMonth() {
        val more = spendingComparison(context, 61_000, 52_000, null)
        assertTrue(more, more.endsWith(" more than this time last month") && "90" in more)
        val less = spendingComparison(context, 40_000, 52_000, null)
        assertTrue(less, less.endsWith(" less than this time last month") && "120" in less)
        assertEquals("Spent this month", spendingComparison(context, 40_000, 40_000, null))
        assertEquals("Spent this month", spendingComparison(context, 40_000, null, null))
        assertEquals("Spent this month", spendingComparison(context, null, 52_000, null))
    }
}
