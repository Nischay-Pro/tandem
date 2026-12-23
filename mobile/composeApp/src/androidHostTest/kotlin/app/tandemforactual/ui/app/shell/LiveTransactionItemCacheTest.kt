package app.tandemforactual.ui.app.shell

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.format.TransactionDateLabels
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class LiveTransactionItemCacheTest {
    private val inputs =
        LiveTransactionInputs(
            accountRecords = emptyList(),
            payeeRecords = emptyList(),
            categoryRecords = emptyList(),
            displaySettings = null,
            merchantIconMatcher = null,
            todayIso = "2026-12-07",
            dateLabels = TransactionDateLabels("Today", "Yesterday", "No date"),
            missing = MissingNames("No payee", "No account", "Deleted payee", "Deleted account", "Deleted category"),
        )

    @Test
    fun reusesRowsOfUnchangedRecords() {
        val cache = LiveTransactionItemCache()
        val first = cache.build(listOf(transaction("a", 100), transaction("b", 200)), inputs)
        val second = cache.build(listOf(transaction("a", 100), transaction("b", 250), transaction("c", 300)), inputs)

        assertEquals(listOf("a", "b", "c"), second.map { it.recordId })
        assertSame(first[0], second[0])
        assertNotSame(first[1], second[1])
        assertEquals(250L, second[1].amountMinorUnits)
    }

    @Test
    fun rebuildsEveryRowWhenTheInputsChange() {
        val cache = LiveTransactionItemCache()
        val first = cache.build(listOf(transaction("a", 100)), inputs)
        val second = cache.build(listOf(transaction("a", 100)), inputs.copy(todayIso = "2026-12-08"))

        assertNotSame(first[0], second[0])
        assertEquals(first, second)
    }

    @Test
    fun skipsRecordsWithoutAnAmountEachTime() {
        val cache = LiveTransactionItemCache()
        val records = listOf(transaction("a", null), transaction("b", 100))

        assertEquals(listOf("b"), cache.build(records, inputs).map { it.recordId })
        assertEquals(listOf("b"), cache.build(records, inputs).map { it.recordId })
    }
}

private fun transaction(
    id: String,
    amount: Long?,
) = BudgetRecordEntity(
    budgetId = "budget",
    recordType = "transaction",
    recordId = id,
    remoteJson = null,
    remoteRevision = "revision",
    localJson = null,
    localDeleted = false,
    remoteDeleted = false,
    syncGeneration = "generation",
    recordDate = "2026-12-01",
    accountId = null,
    categoryId = null,
    payeeId = null,
    amountMinor = amount,
    budgetMonth = null,
)
