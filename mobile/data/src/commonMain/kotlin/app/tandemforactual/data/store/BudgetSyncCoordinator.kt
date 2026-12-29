package app.tandemforactual.data.store

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// WorkManager creates its own coordinator and Room instance in the app process.
// Serialize recovery and write finalization across those coordinator instances.
private val processSyncMutex = Mutex()

/** Runs [erase] while nothing syncs, after which a sync that began earlier can't write anything. */
suspend fun <T> withoutSyncing(erase: suspend () -> T): T {
    noteBudgetErasure()
    return processSyncMutex.withLock {
        noteBudgetErasure()
        erase()
    }
}

private const val MAX_ERROR_CODE_LENGTH = 100
private const val SYNC_REQUEST_FAILED = "sync-request-failed"
internal const val CANCELLED_SYNC = "sync-cancelled"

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

/**
 * Coordinates one local budget with the Tandem snapshot, change feed, and durable write journal. Work that syncs more than
 * once passes the [budgetErasures] it started with, so none of its syncs outlives an erase.
 */
class BudgetSyncCoordinator(
    private val repository: LocalBudgetRepository,
    private val remote: BudgetSyncRemote,
    private val erasuresAtStart: Int? = null,
) {
    private val reader = BudgetSyncReader(repository, remote)
    private val writes = BudgetWriteSync(repository, remote)

    /**
     * Refreshes budget access before syncing writes, or checks one uncertain operation without sending writes. A sync
     * that fails is marked failed unless an erase stopped it, and a cancelled one leaves the state from before it; a
     * remote failure is thrown as the remote's own error.
     */
    suspend fun synchronize(
        budgetId: String,
        encryptionPassword: String? = null,
        sendQueuedWrites: Boolean = true,
        reconcileUncertainOperationId: String? = null,
    ): BudgetSyncSummary {
        val began = erasuresAtStart ?: budgetErasures.value
        return processSyncMutex.withLock {
            stopIfErasedSince(began)
            refuseOtherServer(budgetId, claim = true)
            var failureCode: String? = if (reconcileUncertainOperationId == null) SYNC_REQUEST_FAILED else null
            try {
                require(reconcileUncertainOperationId == null || reconcileUncertainOperationId.isNotBlank()) {
                    "Operation ID must not be blank"
                }
                require(reconcileUncertainOperationId == null || !sendQueuedWrites) {
                    "A status-only check cannot send queued writes"
                }
                syncStep { synchronizeLocked(budgetId, encryptionPassword, sendQueuedWrites, reconcileUncertainOperationId) }
                    .onSuccess { failureCode = null }
                    .getOrElse { error ->
                        failureCode = failureCode?.let { error.syncErrorCode() }
                        throw (error as? BudgetSyncTransportException)?.cause ?: error
                    }
            } catch (error: CancellationException) {
                failureCode = failureCode?.let { CANCELLED_SYNC }
                throw error
            } finally {
                failureCode?.takeIf { began == budgetErasures.value }?.let { recordSyncFailure(budgetId, it) }
            }
        }
    }

    /** A budget from another server than the signed-in one never syncs here; a sync ties an untied budget to it. */
    private suspend fun refuseOtherServer(
        budgetId: String,
        claim: Boolean,
    ) {
        val ours = if (claim) repository.writeLock.claimForSync(budgetId) else repository.writeLock.serverReasonFor(budgetId) == null
        if (!ours) throw BudgetReadOnlyException(ReadOnlyReason.OTHER_SERVER)
    }

    private suspend fun synchronizeLocked(
        budgetId: String,
        encryptionPassword: String?,
        sendQueuedWrites: Boolean,
        reconcileUncertainOperationId: String?,
    ): BudgetSyncSummary {
        repository.recoverInterruptedSyncWrites()
        repository.pruneTerminalWrites()
        repository.showWaitingTransferSides(budgetId)
        if (reconcileUncertainOperationId == null) repository.markSyncStarted(budgetId)
        val transactionIds: suspend (Set<String>) -> Map<String, String> = { remote.transactionIds(budgetId, it, encryptionPassword) }
        repository.adoptTransactionIds(budgetId, transactionIds)
        // Verify current budget access before treating an operation 404 as safe to retry.
        val sync = reader.refresh(budgetId, encryptionPassword)
        // The screen shows the old ids until this refresh, so an edit made while it ran can still use one.
        repository.adoptTransactionIds(budgetId, transactionIds)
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
        code: String,
    ) {
        withContext(NonCancellable) {
            runCatching { repository.markSyncFailed(budgetId, code) }
        }
    }

    /** Removes a local uncertain write only after the server records the discard. */
    suspend fun discardUncertainWrite(
        budgetId: String,
        operationId: String,
    ): RemoteOperationResult =
        processSyncMutex.withLock {
            refuseOtherServer(budgetId, claim = false)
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
        else -> SYNC_REQUEST_FAILED
    }

internal fun String.safeCode(): String =
    takeIf {
        length in 1..MAX_ERROR_CODE_LENGTH && all { character -> character.isLetterOrDigit() || character == '-' || character == '_' }
    }
        ?: "remote-error"
