package app.tandemforactual.api.client

import app.tandemforactual.data.actual.OperationOutcome
import app.tandemforactual.data.actual.OperationStatus
import app.tandemforactual.data.actual.TANDEM_ID_PREFIX
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetSyncRemote
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.BudgetSyncTransportException
import app.tandemforactual.data.store.RemoteBudgetChangePage
import app.tandemforactual.data.store.RemoteBudgetSnapshot
import app.tandemforactual.data.store.RemoteBudgetSnapshotPage
import app.tandemforactual.data.store.RemoteOperationResult
import app.tandemforactual.data.store.RemoteOperationStatus
import app.tandemforactual.data.store.RemoteTransactionRecord
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DirectBudgetSyncRemote internal constructor(
    client: TandemApiClient,
    snapshotPage: Int,
    maxChanges: Int,
) : BudgetSyncRemote {
    constructor(client: TandemApiClient) : this(client, SNAPSHOT_PAGE, MAX_CHANGES)

    private val budgets = DirectBudgetCalls(client, snapshotPage, maxChanges)

    override suspend fun readSnapshot(
        budgetId: String,
        encryptionPassword: String?,
    ): RemoteBudgetSnapshot = transport { budgets.readSnapshot(budgetId, encryptionPassword) }

    override suspend fun readSnapshotPage(
        budgetId: String,
        generation: String?,
        cursor: String?,
        afterType: String?,
        afterId: String?,
        limit: Int,
        encryptionPassword: String?,
    ): RemoteBudgetSnapshotPage =
        transport { budgets.readSnapshotPage(budgetId, generation, cursor, afterType, afterId, limit, encryptionPassword) }

    override suspend fun readChanges(
        budgetId: String,
        generation: String,
        cursor: String,
        throughCursor: String?,
        encryptionPassword: String?,
    ): RemoteBudgetChangePage = transport { budgets.readChanges(budgetId, generation, cursor, throughCursor, encryptionPassword) }

    override suspend fun submitOperation(
        operation: OutboxOperationEntity,
        encryptionPassword: String?,
    ): RemoteOperationResult = transport { budgets.submitOperation(operation, encryptionPassword) }

    override suspend fun readOperation(
        operation: OutboxOperationEntity,
        encryptionPassword: String?,
    ): RemoteOperationResult = transport { budgets.readOperation(operation, encryptionPassword) }

    override suspend fun transactionIds(
        budgetId: String,
        tandemIds: Set<String>,
        encryptionPassword: String?,
    ): Map<String, String> = transport { budgets.transactionIds(budgetId, tandemIds, encryptionPassword) }

    override suspend fun readTransaction(
        budgetId: String,
        transactionId: String,
        encryptionPassword: String?,
    ): RemoteTransactionRecord? = transport { budgets.readTransaction(budgetId, transactionId, encryptionPassword) }

    private inline fun <T> transport(call: () -> T): T =
        try {
            call()
        } catch (error: TandemApiException) {
            throw BudgetSyncTransportException(error)
        }
}

private class DirectBudgetCalls(
    private val client: TandemApiClient,
    private val snapshotPage: Int,
    private val maxChanges: Int,
) : BudgetSyncRemote {
    private val pages = Mutex()
    private var staged: DirectProjection? = null

    /** Every record of a fresh snapshot, read page by page; only for callers that want it all at once. */
    private suspend fun snapshot(
        budgetId: String,
        password: String?,
    ): RemoteBudgetSnapshot {
        var page = readSnapshotPage(budgetId, null, null, null, null, snapshotPage, password)
        val first = page
        val records = page.records.toMutableList()
        while (page.hasMore) {
            page = readSnapshotPage(budgetId, page.generation, page.cursor, page.nextAfterType, page.nextAfterId, snapshotPage, password)
            records += page.records
        }
        return RemoteBudgetSnapshot(budgetId, first.generation, first.cursor, records, first.displaySettings)
    }

    override suspend fun readSnapshot(
        budgetId: String,
        encryptionPassword: String?,
    ): RemoteBudgetSnapshot = snapshot(budgetId, encryptionPassword)

    override suspend fun readSnapshotPage(
        budgetId: String,
        generation: String?,
        cursor: String?,
        afterType: String?,
        afterId: String?,
        limit: Int,
        encryptionPassword: String?,
    ): RemoteBudgetSnapshotPage =
        pages.withLock {
            val budget = client.budget(budgetId, encryptionPassword)
            val resumed = staged?.takeIf { afterType != null && generation == budget.cacheGeneration && it.cursor == cursor }
            if (afterType != null && resumed == null) return@withLock restartSnapshot(budgetId, generation, cursor)
            val current = resumed ?: checkNotNull(client.call { budget.refreshProjection(client.today(), null) })
            val read =
                budget.stagedPage(current, afterType, afterId, limit, first = resumed == null)
                    ?: return@withLock restartSnapshot(budgetId, generation, cursor)
            staged = current.takeIf { read.second }
            val page = read.first
            RemoteBudgetSnapshotPage(
                budgetId = budgetId,
                generation = budget.cacheGeneration,
                cursor = current.cursor,
                records = page,
                hasMore = read.second,
                resetRequired = false,
                nextAfterType = page.lastOrNull()?.recordType.takeIf { read.second },
                nextAfterId = page.lastOrNull()?.recordId.takeIf { read.second },
                displaySettings = current.displaySettings,
            )
        }

    /** The staged snapshot this page continues is gone, so the caller has to start the snapshot over. */
    private fun restartSnapshot(
        budgetId: String,
        generation: String?,
        cursor: String?,
    ) = RemoteBudgetSnapshotPage(
        budgetId = budgetId,
        generation = generation.orEmpty(),
        cursor = cursor.orEmpty(),
        records = emptyList(),
        hasMore = false,
        resetRequired = true,
        nextAfterType = null,
        nextAfterId = null,
        displaySettings = null,
    )

    /** Sends only the records whose revision changed since the cache's cursor, or asks for a full snapshot. */
    override suspend fun readChanges(
        budgetId: String,
        generation: String,
        cursor: String,
        throughCursor: String?,
        encryptionPassword: String?,
    ): RemoteBudgetChangePage {
        val budget = client.budget(budgetId, encryptionPassword)
        return when (val found = client.call { budget.changesSince(client.today(), generation, cursor, maxChanges) }) {
            ProjectedChanges.Unchanged -> {
                RemoteBudgetChangePage(budgetId, generation, cursor, cursor, cursor, false, false, emptyList())
            }

            is ProjectedChanges.Reset -> {
                RemoteBudgetChangePage(
                    budgetId,
                    budget.cacheGeneration,
                    found.cursor,
                    found.cursor,
                    found.cursor,
                    hasMore = false,
                    resetRequired = true,
                    changes = emptyList(),
                )
            }

            is ProjectedChanges.Changes -> {
                RemoteBudgetChangePage(
                    budgetId,
                    generation,
                    found.cursor,
                    found.cursor,
                    found.cursor,
                    hasMore = false,
                    resetRequired = false,
                    changes = found.changes,
                    displaySettings = found.displaySettings,
                )
            }
        }
    }

    override suspend fun submitOperation(
        operation: OutboxOperationEntity,
        encryptionPassword: String?,
    ): RemoteOperationResult {
        val budget = client.budget(operation.budgetId, encryptionPassword)
        val outcome =
            try {
                client.call { budget.submit(operation) }
            } catch (error: TandemApiException) {
                throw submitFailure(error)
            }
        try {
            client.call { budget.sync() }
        } catch (error: TandemApiException) {
            if (outcome.status == OperationStatus.COMMITTED) {
                throw BudgetSyncRemoteException(error.errorCode, error.httpStatus, error, awaitingUpload = true)
            }
        }
        return result(operation, outcome)
    }

    override suspend fun readOperation(
        operation: OutboxOperationEntity,
        encryptionPassword: String?,
    ): RemoteOperationResult {
        val budget = client.budget(operation.budgetId, encryptionPassword)
        val outcome =
            client.call { budget.outcome(operation.operationId) }
                ?: return RemoteOperationResult(
                    operation.operationId,
                    operation.budgetId,
                    operation.recordId,
                    RemoteOperationStatus.QUEUED,
                    null,
                )
        return result(operation, outcome)
    }

    /** Syncs first, so a transaction another device already sent is found; one that was never sent keeps its UUID. */
    override suspend fun transactionIds(
        budgetId: String,
        tandemIds: Set<String>,
        encryptionPassword: String?,
    ): Map<String, String> {
        val budget = client.budget(budgetId, encryptionPassword)
        client.call { budget.sync() }
        val added = budget.transactionIds(tandemIds)
        return tandemIds.associateWith { added[it] ?: it.removePrefix(TANDEM_ID_PREFIX) }
    }

    override suspend fun readTransaction(
        budgetId: String,
        transactionId: String,
        encryptionPassword: String?,
    ): RemoteTransactionRecord? =
        client.budget(budgetId, encryptionPassword).transactionRecord(transactionId)?.let(BudgetSyncJson::directTransaction)
}

private const val MAX_CHANGES = 2_000
private const val SNAPSHOT_PAGE = 2_000

private fun result(
    operation: OutboxOperationEntity,
    outcome: OperationOutcome,
) = RemoteOperationResult(
    operationId = outcome.operationId,
    budgetId = operation.budgetId,
    transactionId = operation.recordId,
    status =
        when (outcome.status) {
            OperationStatus.COMMITTED -> RemoteOperationStatus.COMMITTED
            OperationStatus.CONFLICT -> RemoteOperationStatus.CONFLICT
            OperationStatus.REJECTED -> RemoteOperationStatus.REJECTED
        },
    errorCode = outcome.errorCode ?: if (outcome.status == OperationStatus.CONFLICT) "transaction-conflict" else null,
    conflictType = outcome.conflictType,
    conflictingFields = outcome.conflictingFields,
)

private fun submitFailure(error: TandemApiException): Exception =
    when {
        error.httpStatus == HTTP_UNPROCESSABLE -> BudgetSyncRemoteException(error.errorCode, HTTP_UNPROCESSABLE, error)
        error.errorCode == READ_ONLY_ERROR -> BudgetSyncRemoteException(error.errorCode, HTTP_FORBIDDEN, error)
        else -> error
    }
