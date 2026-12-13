package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.fail
import kotlinx.coroutines.Dispatchers

open class LocalBudgetRepositoryFixtures {
    protected fun newDatabase(): TandemDatabase =
        openTandemDatabase(
            Room
                .inMemoryDatabaseBuilder<TandemDatabase>()
                .setQueryCoroutineContext(Dispatchers.IO),
        )

    protected suspend fun LocalBudgetRepository.applySnapshot(
        budgetId: String,
        generation: String,
        cursor: String,
        records: List<RemoteBudgetRecord>,
    ): FullSnapshotResult =
        applyFullSnapshot(
            budgetId = budgetId,
            generation = generation,
            cursor = cursor,
            expectedCheckpoint = readSyncCheckpoint(budgetId),
            records = records,
        )

    protected fun persistentDatabase(path: String): TandemDatabase =
        openTandemDatabase(
            Room
                .databaseBuilder<TandemDatabase>(name = path)
                .setQueryCoroutineContext(Dispatchers.IO),
        )

    protected fun outboxOperation(
        operationId: String,
        idempotencyKey: String,
        recordId: String,
        status: String,
        attemptCount: Int,
    ): OutboxOperationEntity =
        OutboxOperationEntity(
            operationId = operationId,
            idempotencyKey = idempotencyKey,
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = recordId,
            action = LocalWriteAction.UPDATE.name,
            baseRevision = "revision-1",
            baseSnapshotJson = "{}",
            patchJson = "{}",
            optimisticJson = "{}",
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = status,
            attemptCount = attemptCount,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 100L,
        )

    protected fun transaction(
        recordId: String = "txn-1",
        revision: String = "revision-1",
        bodyJson: String = """{"id":"$recordId","amount":1000}""",
        generation: String = GENERATION,
        date: String? = "2026-10-01",
        accountId: String? = "checking",
        categoryId: String? = "food",
        payeeId: String? = "market",
        amountMinor: Long = 1000L,
        budgetMonth: String? = null,
    ): RemoteBudgetRecord =
        RemoteBudgetRecord(
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = recordId,
            revision = revision,
            bodyJson = bodyJson,
            generation = generation,
            recordDate = date,
            accountId = accountId,
            categoryId = categoryId,
            payeeId = payeeId,
            amountMinor = amountMinor,
            budgetMonth = budgetMonth,
        )

    protected fun transactionChange(
        recordId: String = "txn-1",
        generation: String = GENERATION,
    ): BudgetChange.Upsert = BudgetChange.Upsert(transaction(recordId = recordId, generation = generation))

    protected fun updateRequest(
        operationId: String = "op-1",
        idempotencyKey: String = "key-1",
        recordId: String = "txn-1",
        action: LocalWriteAction = LocalWriteAction.UPDATE,
        baseRevision: String? = "revision-1",
        baseSnapshot: String? = """{"id":"$recordId","amount":1000}""",
        patch: String = "{\"amount\":1200}",
        optimistic: String? = """{"id":"$recordId","amount":1200}""",
        projection: LocalRecordProjection? =
            LocalRecordProjection(
                recordDate = "2026-10-01",
                accountId = "checking",
                categoryId = "food",
                payeeId = "market",
                amountMinor = 1200L,
                budgetMonth = null,
            ),
        supersedesConflictOperationId: String? = null,
    ): LocalWriteRequest =
        LocalWriteRequest(
            operationId = operationId,
            idempotencyKey = idempotencyKey,
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = recordId,
            action = action,
            baseRevision = baseRevision,
            baseSnapshotJson = baseSnapshot,
            patchJson = patch,
            optimisticJson = optimistic,
            optimisticProjection = projection,
            createdAtEpochMs = 100L,
            supersedesConflictOperationId = supersedesConflictOperationId,
        )

    protected fun createRequest(
        operationId: String = "create-op-1",
        idempotencyKey: String = "create-key-1",
        recordId: String = "txn-local",
        optimistic: String = """{"id":"$recordId","amount":1200}""",
        amountMinor: Long = 1200L,
    ): LocalWriteRequest =
        updateRequest(
            operationId = operationId,
            idempotencyKey = idempotencyKey,
            recordId = recordId,
            action = LocalWriteAction.CREATE,
            baseRevision = null,
            baseSnapshot = null,
            patch = optimistic,
            optimistic = optimistic,
            projection =
                LocalRecordProjection(
                    recordDate = "2026-10-01",
                    accountId = "checking",
                    categoryId = "food",
                    payeeId = "market",
                    amountMinor = amountMinor,
                    budgetMonth = null,
                ),
        )

    protected suspend inline fun <reified T : Throwable> assertFails(noinline block: suspend () -> Any?) {
        try {
            block()
            fail("Expected ${T::class.simpleName}")
        } catch (error: Throwable) {
            if (error !is T) throw error
        }
    }

    protected companion object {
        const val BUDGET = "budget-1"
        const val GENERATION = "generation-1"
    }
}
