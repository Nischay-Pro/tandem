package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class TransactionDayOrderTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun aDaysTransactionsListNewestFirstByActualsSortOrder() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        ordered("first", 1),
                        ordered("third", 3),
                        ordered("second", 2),
                        transaction(recordId = "older", date = "2026-09-30"),
                    ),
                )
                repository.enqueueWrite(createRequest(recordId = "added"))
                repository.enqueueWrite(updateRequest(recordId = "first", baseSnapshot = body("first", 1)))

                val first = repository.findTransactionPage(BUDGET, limit = 3)
                val last = first.last()
                val rest =
                    repository.findTransactionPage(
                        BUDGET,
                        cursorDate = last.recordDate,
                        cursorId = last.recordId,
                        limit = 3,
                        cursorSortOrder = last.sortOrder,
                    )

                assertEquals(listOf("added", "third", "second"), first.map { it.recordId })
                assertEquals(listOf("first", "older"), rest.map { it.recordId })
                assertEquals(
                    listOf("added", "third", "second", "first", "older"),
                    repository.observeSearchableTransactions(BUDGET).first().map { it.recordId },
                )
            } finally {
                database.close()
            }
        }

    private fun ordered(
        recordId: String,
        sortOrder: Long,
    ) = transaction(recordId = recordId, bodyJson = body(recordId, sortOrder))

    private fun body(
        recordId: String,
        sortOrder: Long,
    ) = """{"id":"$recordId","amount":1000,"sortOrder":$sortOrder}"""
}
