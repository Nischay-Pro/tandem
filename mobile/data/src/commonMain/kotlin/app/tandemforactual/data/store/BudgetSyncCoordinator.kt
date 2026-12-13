package app.tandemforactual.data.store

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// WorkManager creates its own coordinator and Room instance in the app process.
// Serialize recovery and write finalization across those coordinator instances.
private val processSyncMutex = Mutex()

private const val MAX_ERROR_CODE_LENGTH = 100

data class BudgetSyncSummary(
    val fullSnapshotApplied: Boolean,
    val changePagesApplied: Int,
    val changesApplied: Int,
    val writesCommitted: Int,
    val writesConflicted: Int,
    val writesRejected: Int,
    val writesUncertain: Int,
    val operationStatusErrorCode: String? = null,
)

/** Coordinates one local budget with the Tandem snapshot, change feed, and durable write journal. */
class BudgetSyncCoordinator(
    private val repository: LocalBudgetRepository,
    private val remote: BudgetSyncRemote,
) {
    private val reader = BudgetSyncReader(repository, remote)
    private val writes = BudgetWriteSync(repository, remote)

    /** Refreshes budget access before syncing writes, or checks one uncertain operation without sending writes. */
    suspend fun synchronize(
        budgetId: String,
        encryptionPassword: String? = null,
        sendQueuedWrites: Boolean = true,
        reconcileUncertainOperationId: String? = null,
    ): BudgetSyncSummary =
        processSyncMutex.withLock {
            try {
                require(reconcileUncertainOperationId == null || reconcileUncertainOperationId.isNotBlank()) {
                    "Operation ID must not be blank"
                }
                require(reconcileUncertainOperationId == null || !sendQueuedWrites) {
                    "A status-only check cannot send queued writes"
                }
                synchronizeLocked(budgetId, encryptionPassword, sendQueuedWrites, reconcileUncertainOperationId)
            } catch (error: Exception) {
                if (reconcileUncertainOperationId == null) recordSyncFailure(budgetId, error)
                throw error
            }
        }

    private suspend fun synchronizeLocked(
        budgetId: String,
        encryptionPassword: String?,
        sendQueuedWrites: Boolean,
        reconcileUncertainOperationId: String?,
    ): BudgetSyncSummary {
        repository.recoverInterruptedSyncWrites()
        repository.pruneTerminalWrites()
        if (reconcileUncertainOperationId == null) repository.markSyncStarted(budgetId)
        // Verify current budget access before treating an operation 404 as safe to retry.
        val sync = reader.refresh(budgetId, encryptionPassword)
        val counts =
            if (sendQueuedWrites || reconcileUncertainOperationId != null) {
                writes.synchronize(budgetId, encryptionPassword, sync.generation, reconcileUncertainOperationId, sendQueuedWrites)
            } else {
                WriteCounts()
            }
        val settled =
            if (counts.committed > 0) reader.refresh(budgetId, encryptionPassword) else SyncPass(generation = sync.generation)
        return BudgetSyncSummary(
            fullSnapshotApplied = sync.fullSnapshotApplied || settled.fullSnapshotApplied,
            changePagesApplied = sync.changePagesApplied + settled.changePagesApplied,
            changesApplied = sync.changesApplied + settled.changesApplied,
            writesCommitted = counts.committed,
            writesConflicted = counts.conflicted,
            writesRejected = counts.rejected,
            writesUncertain = counts.uncertain,
            operationStatusErrorCode = counts.operationStatusErrorCode,
        )
    }

    private suspend fun recordSyncFailure(
        budgetId: String,
        error: Exception,
    ) {
        if (error is CancellationException) {
            withContext(NonCancellable) {
                runCatching { repository.markSyncFailed(budgetId, "sync-cancelled") }
            }
            return
        }
        try {
            repository.markSyncFailed(budgetId, error.syncErrorCode())
        } catch (_: Exception) {
            // Keep the original sync failure as the caller-visible error.
        }
    }

    /** Removes a local uncertain write only after the server records the discard. */
    suspend fun discardUncertainWrite(
        budgetId: String,
        operationId: String,
    ): RemoteOperationResult =
        processSyncMutex.withLock {
            val local =
                repository.findWrite(operationId)
                    ?: throw NoSuchElementException("Local write not found")
            if (local.budgetId != budgetId || local.status != "uncertain") {
                throw InvalidLocalWriteException("Only an uncertain write in this budget can be discarded")
            }
            val result = remote.discardUncertainOperation(operationId)
            if (
                result.operationId != local.operationId ||
                result.budgetId != local.budgetId ||
                result.transactionId != local.recordId
            ) {
                throw BudgetSyncProtocolException("Discard response does not match its local outbox entry")
            }
            if (result.status == RemoteOperationStatus.REJECTED && result.errorCode == "discarded-by-user") {
                repository.discardWrite(operationId)
            }
            result
        }
}

internal fun Throwable.syncErrorCode(): String =
    when (this) {
        is BudgetSyncRemoteException -> errorCode.safeCode()
        is BudgetSyncProtocolException -> "invalid-sync-response"
        else -> "sync-request-failed"
    }

internal fun String.safeCode(): String =
    takeIf {
        length in 1..MAX_ERROR_CODE_LENGTH && all { character -> character.isLetterOrDigit() || character == '-' || character == '_' }
    }
        ?: "remote-error"
