package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.OperationOutcome
import app.tandemforactual.data.actual.OperationStatus
import app.tandemforactual.data.actual.TANDEM_ID_PREFIX
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetChange
import app.tandemforactual.data.store.BudgetSyncRemote
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.BudgetSyncTransportException
import app.tandemforactual.data.store.RemoteBudgetChangePage
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.RemoteBudgetSnapshot
import app.tandemforactual.data.store.RemoteBudgetSnapshotPage
import app.tandemforactual.data.store.RemoteOperationResult
import app.tandemforactual.data.store.RemoteOperationStatus
import app.tandemforactual.data.store.RemoteTransactionRecord
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DirectBudgetSyncRemote(
    client: TandemApiClient,
) : BudgetSyncRemote {
    private val budgets = DirectBudgetCalls(client)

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
) : BudgetSyncRemote {
    private val pages = Mutex()
    private var staged: RemoteBudgetSnapshot? = null

    private suspend fun snapshot(
        budgetId: String,
        password: String?,
    ): RemoteBudgetSnapshot = checkNotNull(projection(budgetId, password, null)).snapshot

    /** A fresh projection with its cursor in the cache's form, or null when the one served at [servedCursor] is current. */
    private suspend fun projection(
        budgetId: String,
        password: String?,
        servedCursor: String?,
    ): DirectProjection? {
        val budget = client.budget(budgetId, password)
        val fresh = client.call { budget.refreshProjection(client.today(), servedCursor) } ?: return null
        val projection = fresh.snapshot
        val synced = ActualTimestamp.parse(projection.cursor)
        val cursor = synced?.let { (it.millis * 65_536 + it.counter).toString() } ?: "0"
        return DirectProjection(
            projection.copy(
                cursor = cursor,
                records =
                    projection.records.sortedWith(
                        compareBy<RemoteBudgetRecord> {
                            it.recordType
                        }.thenBy { it.recordId },
                    ),
            ),
            fresh.state,
        )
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
            val continuing =
                staged?.takeIf { afterType != null && it.budgetId == budgetId && it.generation == generation && it.cursor == cursor }
            if (afterType != null && continuing == null) {
                return@withLock restartSnapshot(budgetId, generation, cursor)
            }
            val current =
                continuing
                    ?: checkNotNull(projection(budgetId, encryptionPassword, null)).let { fresh ->
                        fresh.snapshot.also {
                            staged = it
                            client.budget(budgetId, encryptionPassword).saveServedProjection(
                                it.cursor,
                                fresh.state,
                                it.records.associate { record ->
                                    (
                                        record.recordType to
                                            record.recordId
                                    ) to
                                        record.revision
                                },
                            )
                        }
                    }
            val start =
                if (afterType == null) {
                    0
                } else {
                    current.records.indexOfFirst { it.recordType == afterType && it.recordId == afterId } + 1
                }
            if (afterType != null && start == 0) return@withLock restartSnapshot(budgetId, generation, cursor)
            val page = current.records.drop(start).take(limit)
            val hasMore = start + page.size < current.records.size
            if (!hasMore) staged = null
            RemoteBudgetSnapshotPage(
                budgetId = budgetId,
                generation = current.generation,
                cursor = current.cursor,
                records = page,
                hasMore = hasMore,
                resetRequired = false,
                nextAfterType = page.lastOrNull()?.recordType.takeIf { hasMore },
                nextAfterId = page.lastOrNull()?.recordId.takeIf { hasMore },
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
        val unchanged = cursor.takeIf { generation == budget.cacheGeneration }
        val projection =
            projection(budgetId, encryptionPassword, unchanged)
                ?: return RemoteBudgetChangePage(budgetId, generation, cursor, cursor, cursor, false, false, emptyList())
        val fresh = projection.snapshot
        val (servedCursor, served) = budget.servedProjection()
        val stale =
            fresh.generation != generation ||
                servedCursor != cursor ||
                fresh.cursor.toLong() < (cursor.toLongOrNull() ?: Long.MAX_VALUE)
        return if (stale) {
            RemoteBudgetChangePage(
                budgetId,
                fresh.generation,
                fresh.cursor,
                fresh.cursor,
                fresh.cursor,
                hasMore = false,
                resetRequired = true,
                changes = emptyList(),
            )
        } else {
            changePage(budget, budgetId, generation, projection, served)
        }
    }

    private suspend fun changePage(
        budget: ActualDirectBudget,
        budgetId: String,
        generation: String,
        projection: DirectProjection,
        served: Map<Pair<String, String>, String>,
    ): RemoteBudgetChangePage {
        val fresh = projection.snapshot
        val current = fresh.records.associateBy { it.recordType to it.recordId }
        val changes =
            current.values.filter { served[it.recordType to it.recordId] != it.revision }.map { BudgetChange.Upsert(it) } +
                served.keys.filter { it !in current }.map { (type, id) ->
                    BudgetChange.Delete(budgetId, type, id, served.getValue(type to id))
                }
        budget.saveServedProjection(fresh.cursor, projection.state, current.mapValues { it.value.revision })
        return RemoteBudgetChangePage(
            budgetId,
            generation,
            fresh.cursor,
            fresh.cursor,
            fresh.cursor,
            hasMore = false,
            resetRequired = false,
            changes = changes,
            displaySettings = fresh.displaySettings,
        )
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
