package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.TandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class SettledDeletesTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun aRowHiddenWithNothingWaitingShowsAgainAtTheNextSync() =
        withPair { repository, database ->
            hide(database, OUT_ID)
            assertFalse(repository.isWaitingDelete(BUDGET, OUT_ID))

            repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c1", "c2", emptyList()))

            val row = assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", OUT_ID))
            assertFalse(row.localDeleted)
            assertEquals(-1000L, repository.readAccountBalance(BUDGET, "checking"))
        }

    @Test
    fun aWaitingDeleteKeepsBothSidesHidden() =
        withPair { repository, database ->
            repository.enqueueWrite(delete("op-del", OUT_ID, OUT_JSON))

            repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c1", "c2", emptyList()))

            assertTrue(repository.isWaitingDelete(BUDGET, OUT_ID))
            assertFalse(repository.isWaitingDelete(BUDGET, IN_ID))
            listOf(OUT_ID, IN_ID).forEach {
                assertTrue(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", it)).localDeleted)
            }
            assertFalse(repository.isWaitingDelete(BUDGET, "missing"))
        }

    @Test
    fun whatActualDeletedStaysGoneAndCanComeBack() =
        withPair { repository, database ->
            hide(database, OUT_ID)
            val gone = BudgetChange.Delete(BUDGET, "transaction", OUT_ID, "revision-2")

            repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c1", "c2", listOf(gone)))

            val row = assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", OUT_ID))
            assertFalse(row.localDeleted)
            assertTrue(row.remoteDeleted)
            assertNull(row.amountMinor)
        }

    private suspend fun hide(
        database: TandemDatabase,
        id: String,
    ) {
        val row: BudgetRecordEntity = assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", id))
        database.budgetRecordDao().put(row.copy(localDeleted = true))
    }

    private fun withPair(block: suspend (LocalBudgetRepository, TandemDatabase) -> Unit): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", transferPair())
                block(repository, database)
            } finally {
                database.close()
            }
        }

    private fun transferPair(): List<RemoteBudgetRecord> =
        listOf(
            transaction(recordId = OUT_ID, bodyJson = OUT_JSON, amountMinor = -1000L),
            transaction(recordId = IN_ID, bodyJson = IN_JSON, accountId = "savings", amountMinor = 1000L),
        )

    private fun delete(
        operationId: String,
        recordId: String,
        baseJson: String,
    ) = LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = "key-$operationId",
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = recordId,
        action = LocalWriteAction.DELETE,
        baseRevision = "revision-1",
        baseSnapshotJson = baseJson,
        patchJson = "{}",
        optimisticJson = null,
        createdAtEpochMs = 101L,
    )

    private companion object {
        const val OUT_ID = "transfer-out"
        const val IN_ID = "transfer-in"
        const val OUT_JSON =
            """{"id":"transfer-out","account":"checking","date":"2026-10-01","amount":-1000,"transferId":"transfer-in"}"""
        const val IN_JSON =
            """{"id":"transfer-in","account":"savings","date":"2026-10-01","amount":1000,"transferId":"transfer-out"}"""
    }
}
