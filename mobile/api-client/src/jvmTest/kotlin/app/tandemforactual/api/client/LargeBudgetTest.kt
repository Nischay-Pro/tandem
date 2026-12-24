package app.tandemforactual.api.client

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SMALL_HEAP_MEGABYTES = 96
private const val TRANSACTIONS = 60_000

class LargeBudgetTest {
    @Test
    fun aBudgetOf60000TransactionsIsProjectedInASmallHeapWithTheSameTotals() {
        val budget = largeBudgetFile(TRANSACTIONS)
        val db = ActualDatabase(BundledSQLiteDriver().open(budget.path))
        val expected = db.first("SELECT COUNT(*) AS n, SUM(amount) AS total FROM v_transactions")!!
        db.close()

        val result = projectInSmallHeap(budget, SMALL_HEAP_MEGABYTES)

        assertEquals("count=${expected["n"]} sum=${expected["total"]}", result.substringBefore(" peakMb"))
    }
}
