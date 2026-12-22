package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class EditDuringFirstSyncTest : BudgetSyncCoordinatorFixtures() {
    @Test
    fun anEditMadeWhileTheRefreshChangesIdsIsSentInTheSameSync(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val fake = FakeBudgetSyncRemote(snapshot(records = listOf(transaction(EARLIER))))
                val remote =
                    object : BudgetSyncRemote by fake {
                        override suspend fun transactionIds(
                            budgetId: String,
                            tandemIds: Set<String>,
                            encryptionPassword: String?,
                        ) = tandemIds.associateWith { ROW }
                    }
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                fake.changeHandler = { _, generation, cursor, _, _ ->
                    val first = cursor == "1"
                    if (first) repository.enqueueWrite(updateRequest(recordId = EARLIER))
                    val changes =
                        listOf(BudgetChange.Upsert(transaction(ROW)), BudgetChange.Delete(BUDGET, "transaction", EARLIER, "revision-1"))
                    changePage(generation, "2", "2", "2", changes = changes.filter { first })
                }
                fake.submitHandler = { operation ->
                    RemoteOperationResult(operation.operationId, BUDGET, operation.recordId, RemoteOperationStatus.COMMITTED, null)
                }
                fake.transactionHandler = { _, id, _ -> remoteTransaction(id, "revision-2", 1_200L) }

                val result = coordinator.synchronize(BUDGET)

                assertEquals(0, result.writesConflicted)
                assertEquals(1, result.writesCommitted)
                assertEquals(listOf(ROW), fake.submittedOperations.map { it.recordId })
                assertEquals(1L, repository.countVisibleRecords(BUDGET, "transaction"))
                assertEquals(1_200L, repository.findRecord(BUDGET, "transaction", ROW)?.amountMinor)
            } finally {
                database.close()
            }
        }

    private companion object {
        const val EARLIER = "tandem:8c88495a-65d9-4531-8392-93bff2c65374"
        const val ROW = "row-1"
    }
}
