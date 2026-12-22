package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.findRecentRecords
import app.tandemforactual.ui.core.state.findSplit
import app.tandemforactual.ui.core.state.transactionWithParent
import app.tandemforactual.ui.feature.transactions.transactionIsReconciled
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OlderTransactionLookupTest {
    @Test
    fun anOldSplitLineFindsItsReconciledParentOutsideTheRecentRecords(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val recent =
                    (1..60).map { day ->
                        val date = "2026-11-${(day % 28 + 1).toString().padStart(2, '0')}"
                        cachedRecord("transaction", "recent-$day", "r", """{"id":"recent-$day","amount":-100,"date":"$date"}""")
                            .copy(recordDate = date)
                    }
                val parent =
                    cachedRecord(
                        "transaction",
                        "old-parent",
                        "r",
                        """{"id":"old-parent","amount":-5000,"date":"2020-01-02","isParent":true,"reconciled":true,""" +
                            """"subtransactions":[{"id":"old-line","amount":-5000,"category":"food"}]}""",
                    ).copy(recordDate = OLD_DATE)
                val line =
                    cachedRecord(
                        "transaction",
                        "old-line",
                        "r",
                        """{"id":"old-line","amount":-5000,"date":"2020-01-02","parentId":"old-parent","category":"food"}""",
                    ).copy(recordDate = OLD_DATE)
                val repository = seedOwnedBudget(database, recent + parent + line)
                val recentIds = repository.findRecentRecords("budget-1", "transaction", limit = 50).map { it.recordId }
                assertEquals(50, recentIds.size)
                assertFalse("old-parent" in recentIds)
                assertFalse("old-line" in recentIds)

                val records = repository.transactionWithParent("budget-1", "old-line")
                assertEquals(listOf("old-line", "old-parent"), records.map { it.recordId })
                assertEquals("old-parent", findSplit(records, "old-line", { null }, { it.toString() })?.parent?.recordId)
                assertTrue(transactionIsReconciled(records, "old-parent"))
                assertEquals(listOf("old-parent"), repository.transactionWithParent("budget-1", "old-parent").map { it.recordId })
                assertEquals(emptyList(), repository.transactionWithParent("budget-1", "missing"))
            } finally {
                database.close()
            }
        }
}

private const val OLD_DATE = "2020-01-02"
