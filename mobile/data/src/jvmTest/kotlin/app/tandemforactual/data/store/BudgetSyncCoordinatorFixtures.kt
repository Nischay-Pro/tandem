package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlinx.coroutines.Dispatchers

internal data class ChangeRequest(
    val cursor: String,
    val throughCursor: String?,
    val encryptionPassword: String?,
)

open class BudgetSyncCoordinatorFixtures {
    protected fun newDatabase(): TandemDatabase =
        openTandemDatabase(
            Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO),
        )

    protected fun persistentDatabase(path: String): TandemDatabase =
        openTandemDatabase(
            Room.databaseBuilder<TandemDatabase>(name = path).setQueryCoroutineContext(Dispatchers.IO),
        )

    protected fun snapshot(
        generation: String = GENERATION,
        cursor: String = "1",
        records: List<RemoteBudgetRecord>,
    ) = RemoteBudgetSnapshot(BUDGET, generation, cursor, records)

    protected fun changePage(
        generation: String,
        current: String,
        through: String,
        next: String,
        hasMore: Boolean = false,
        resetRequired: Boolean = false,
        changes: List<BudgetChange> = emptyList(),
    ) = RemoteBudgetChangePage(BUDGET, generation, current, through, next, hasMore, resetRequired, changes)

    protected fun transaction(
        recordId: String = TXN,
        generation: String = GENERATION,
        revision: String = "revision-1",
        amount: Long = 1000L,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = recordId,
        revision = revision,
        bodyJson = """{"id":"$recordId","amount":$amount}""",
        generation = generation,
        recordDate = "2026-10-01",
        accountId = "checking",
        categoryId = "food",
        payeeId = "market",
        amountMinor = amount,
    )

    protected fun updateRequest(
        operationId: String = WRITE_OPERATION,
        idempotencyKey: String = "write-key",
        recordId: String = TXN,
        action: LocalWriteAction = LocalWriteAction.UPDATE,
        baseRevision: String? = "revision-1",
        baseSnapshot: String? = """{"id":"$recordId","amount":1000}""",
        patch: String = "{\"amount\":1200}",
        optimistic: String? = """{"id":"$recordId","amount":1200}""",
    ) = LocalWriteRequest(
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
        createdAtEpochMs = 100L,
        optimisticProjection =
            if (action == LocalWriteAction.DELETE) {
                null
            } else {
                LocalRecordProjection("2026-10-01", "checking", "food", "market", 1200L, null)
            },
    )

    protected fun remoteTransaction(
        transactionId: String,
        revision: String,
        amount: Long,
    ) = RemoteTransactionRecord(
        transactionId,
        revision,
        """{"id":"$transactionId","amount":$amount}""",
        LocalRecordProjection("2026-10-01", "checking", "food", "market", amount, null),
    )

    protected fun operationResult(
        operationId: String,
        status: RemoteOperationStatus,
        errorCode: String? = null,
    ) = RemoteOperationResult(operationId, BUDGET, TXN, status, errorCode)

    protected inner class FakeBudgetSyncRemote(
        var snapshotResponse: RemoteBudgetSnapshot,
    ) : BudgetSyncRemote {
        val changeRequests = mutableListOf<ChangeRequest>()
        val submittedOperations = mutableListOf<app.tandemforactual.data.database.OutboxOperationEntity>()
        var submitCount = 0
        var discardCount = 0
        var operationPolls = 0
        val operationPasswords = mutableListOf<String?>()
        val operationBudgets = mutableListOf<String>()
        var submitError: Exception? = null
        var discardError: Exception? = null
        var readOperationError: Exception? = null
        var snapshotHandler: suspend (String, String?) -> RemoteBudgetSnapshot = { _, _ -> snapshotResponse }
        var snapshotPageHandler: (suspend (String, String?, String?, String?, String?, Int, String?) -> RemoteBudgetSnapshotPage)? = null
        var changeHandler: suspend (String, String, String, String?, String?) -> RemoteBudgetChangePage =
            { budgetId, generation, cursor, _, _ ->
                RemoteBudgetChangePage(budgetId, generation, cursor, cursor, cursor, false, false, emptyList())
            }
        var submitHandler: suspend (app.tandemforactual.data.database.OutboxOperationEntity) -> RemoteOperationResult =
            { operation -> operationResult(operation.operationId, RemoteOperationStatus.COMMITTED) }
        var operationHandler: suspend (String) -> RemoteOperationResult =
            { operationId -> operationResult(operationId, RemoteOperationStatus.UNCERTAIN) }
        var discardHandler: suspend (String) -> RemoteOperationResult =
            { operationId -> operationResult(operationId, RemoteOperationStatus.UNCERTAIN) }
        var transactionHandler: suspend (String, String, String?) -> RemoteTransactionRecord? =
            { _, _, _ -> null }

        override suspend fun readSnapshot(
            budgetId: String,
            encryptionPassword: String?,
        ) = snapshotHandler(budgetId, encryptionPassword)

        override suspend fun readSnapshotPage(
            budgetId: String,
            generation: String?,
            cursor: String?,
            afterType: String?,
            afterId: String?,
            limit: Int,
            encryptionPassword: String?,
        ): RemoteBudgetSnapshotPage {
            snapshotPageHandler?.let { return it(budgetId, generation, cursor, afterType, afterId, limit, encryptionPassword) }
            val snapshot = snapshotHandler(budgetId, encryptionPassword)
            val resetRequired =
                generation != null &&
                    cursor != null &&
                    (generation != snapshot.generation || cursor != snapshot.cursor)
            return RemoteBudgetSnapshotPage(
                budgetId = snapshot.budgetId,
                generation = snapshot.generation,
                cursor = snapshot.cursor,
                records = if (resetRequired) emptyList() else snapshot.records,
                hasMore = false,
                resetRequired = resetRequired,
                nextAfterType = null,
                nextAfterId = null,
                displaySettings = snapshot.displaySettings.takeIf { afterType == null },
            )
        }

        override suspend fun readChanges(
            budgetId: String,
            generation: String,
            cursor: String,
            throughCursor: String?,
            encryptionPassword: String?,
        ): RemoteBudgetChangePage {
            changeRequests += ChangeRequest(cursor, throughCursor, encryptionPassword)
            return changeHandler(budgetId, generation, cursor, throughCursor, encryptionPassword)
        }

        override suspend fun submitOperation(
            operation: app.tandemforactual.data.database.OutboxOperationEntity,
            encryptionPassword: String?,
        ): RemoteOperationResult {
            submitCount += 1
            submittedOperations += operation
            submitError?.let { throw it }
            return submitHandler(operation)
        }

        override suspend fun readOperation(
            operation: app.tandemforactual.data.database.OutboxOperationEntity,
            encryptionPassword: String?,
        ): RemoteOperationResult {
            operationBudgets += operation.budgetId
            operationPolls += 1
            operationPasswords += encryptionPassword
            readOperationError?.let { throw it }
            return operationHandler(operation.operationId)
        }

        override suspend fun discardUncertainOperation(operationId: String): RemoteOperationResult {
            discardCount += 1
            discardError?.let { throw it }
            return discardHandler(operationId)
        }

        override suspend fun readTransaction(
            budgetId: String,
            transactionId: String,
            encryptionPassword: String?,
        ): RemoteTransactionRecord? = transactionHandler(budgetId, transactionId, encryptionPassword)
    }

    protected companion object {
        const val BUDGET = "budget-1"
        const val TXN = "txn-1"
        const val GENERATION = "generation-1"
        const val GENERATION_2 = "generation-2"
        const val WRITE_OPERATION = "6461dd06-cfe0-4854-9ced-16b7011fb87d"
        const val CREATE_OPERATION = "d56bea93-1cb3-4f3e-9938-54b4c15904d8"
    }
}
