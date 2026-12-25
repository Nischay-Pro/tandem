package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal class WriteCounts {
    var committed = 0
    var conflicted = 0
    var rejected = 0
    var uncertain = 0
    var operationStatusErrorCode: String? = null

    fun record(outcome: WriteOutcome) {
        when (outcome) {
            WriteOutcome.COMMITTED -> committed += 1
            WriteOutcome.CONFLICTED -> conflicted += 1
            WriteOutcome.REJECTED -> rejected += 1
            WriteOutcome.UNCERTAIN -> uncertain += 1
            WriteOutcome.PENDING -> Unit
        }
    }
}

internal enum class WriteOutcome {
    COMMITTED,
    CONFLICTED,
    REJECTED,
    UNCERTAIN,
    PENDING,
}

private data class UncertainWriteResolution(
    val outcome: WriteOutcome,
    val errorCode: String? = null,
)

internal class BudgetWriteSync(
    private val repository: LocalBudgetRepository,
    private val remote: BudgetSyncRemote,
) {
    suspend fun synchronize(
        budgetId: String,
        encryptionPassword: String?,
        generation: String,
        reconcileUncertainOperationId: String?,
        sendQueuedWrites: Boolean,
    ): WriteCounts {
        val counts = WriteCounts()
        val uncertainOperations =
            repository.readPendingWrites(budgetId).filter {
                it.recordType == "transaction" &&
                    it.status == "uncertain" &&
                    (reconcileUncertainOperationId == null || it.operationId == reconcileUncertainOperationId)
            }
        uncertainOperations.forEach { operation ->
            val resolution = reconcileUncertain(operation, generation, encryptionPassword)
            counts.record(resolution.outcome)
            if (operation.operationId == reconcileUncertainOperationId) {
                counts.operationStatusErrorCode = resolution.errorCode
            }
        }

        if (!sendQueuedWrites || repository.hasPendingRecordCreate(budgetId)) return counts

        while (true) {
            val operation = repository.claimNextWrite(budgetId) ?: break
            counts.record(sendClaimed(operation, generation, encryptionPassword))
        }
        return counts
    }

    private suspend fun sendClaimed(
        operation: OutboxOperationEntity,
        generation: String,
        encryptionPassword: String?,
    ): WriteOutcome =
        attempt(operation.operationId, "sync-cancelled-during-send") { remote.submitOperation(operation, encryptionPassword) }
            .fold(
                onSuccess = { submitted -> resolveSubmitted(operation, submitted, generation, encryptionPassword) },
                onFailure = { error -> submitFailed(operation, generation, encryptionPassword, error) },
            )

    private suspend fun submitFailed(
        operation: OutboxOperationEntity,
        generation: String,
        encryptionPassword: String?,
        error: Throwable,
    ): WriteOutcome {
        val remoteError = error as? BudgetSyncRemoteException
        return when {
            remoteError?.isRetryableBeforeSubmission == true -> {
                repository.returnWriteToQueue(operation.operationId, remoteError.errorCode.safeCode(), remoteError.awaitingUpload)
                throw error
            }

            remoteError?.isDefinitiveClientError == true -> {
                repository.markWriteRejected(operation.operationId, error.syncErrorCode())
                WriteOutcome.REJECTED
            }

            else -> {
                pollAfterUncertainSubmit(operation, generation, encryptionPassword, error)
            }
        }
    }

    private suspend fun resolveSubmitted(
        operation: OutboxOperationEntity,
        submitted: RemoteOperationResult,
        generation: String,
        encryptionPassword: String?,
    ): WriteOutcome =
        attempt(operation.operationId, "sync-cancelled-during-resolution") {
            applyOperationResult(operation, submitted, generation, encryptionPassword)
        }.fold(
            onSuccess = { outcome ->
                if (outcome != WriteOutcome.PENDING) outcome else pollAfterUncertainSubmit(operation, generation, encryptionPassword, null)
            },
            onFailure = { error -> pollAfterUncertainSubmit(operation, generation, encryptionPassword, error) },
        )

    private suspend fun pollAfterUncertainSubmit(
        operation: OutboxOperationEntity,
        generation: String,
        encryptionPassword: String?,
        originalError: Throwable?,
    ): WriteOutcome {
        val polled = attempt(operation.operationId, "sync-cancelled-during-poll") { remote.readOperation(operation, encryptionPassword) }
        val outcome =
            polled.fold(
                onSuccess = { result ->
                    attempt(operation.operationId, "sync-cancelled-during-resolution") {
                        applyOperationResult(operation, result, generation, encryptionPassword)
                    }
                },
                onFailure = { error -> Result.failure(error) },
            )
        val uncertainCode =
            outcome.fold(
                onSuccess = { resolved ->
                    if (resolved == WriteOutcome.PENDING) {
                        originalError?.syncErrorCode() ?: polled.getOrNull()?.errorCode?.safeCode() ?: "remote-operation-pending"
                    } else {
                        null
                    }
                },
                onFailure = { error -> error.syncErrorCode() },
            )
        if (uncertainCode == null) return outcome.getOrThrow()
        repository.markWriteUncertain(operation.operationId, uncertainCode)
        return WriteOutcome.UNCERTAIN
    }

    private suspend fun reconcileUncertain(
        operation: OutboxOperationEntity,
        generation: String,
        encryptionPassword: String?,
    ): UncertainWriteResolution =
        syncStep {
            val result = remote.readOperation(operation, encryptionPassword)
            val outcome = applyOperationResult(operation, result, generation, encryptionPassword)
            when {
                outcome != WriteOutcome.PENDING -> {
                    UncertainWriteResolution(outcome)
                }

                result.status == RemoteOperationStatus.QUEUED -> {
                    repository.retryUncertainWrite(operation.operationId)
                    UncertainWriteResolution(WriteOutcome.PENDING)
                }

                else -> {
                    repository.markWriteUncertain(operation.operationId, result.errorCode?.safeCode() ?: "remote-operation-pending")
                    UncertainWriteResolution(WriteOutcome.UNCERTAIN)
                }
            }
        }.getOrElse { error ->
            repository.markWriteUncertain(operation.operationId, error.syncErrorCode())
            UncertainWriteResolution(WriteOutcome.UNCERTAIN, error.syncErrorCode())
        }

    private suspend fun applyOperationResult(
        local: OutboxOperationEntity,
        remoteResult: RemoteOperationResult,
        generation: String,
        encryptionPassword: String?,
    ): WriteOutcome {
        if (remoteResult.operationId != local.operationId ||
            remoteResult.budgetId != local.budgetId ||
            remoteResult.transactionId != local.recordId
        ) {
            throw BudgetSyncProtocolException("Operation response does not match its local outbox entry")
        }
        return when (remoteResult.status) {
            RemoteOperationStatus.QUEUED,
            RemoteOperationStatus.APPLYING,
            RemoteOperationStatus.UNCERTAIN,
            -> {
                WriteOutcome.PENDING
            }

            RemoteOperationStatus.COMMITTED -> {
                if (local.action == "DELETE") {
                    repository.markWriteCommitted(local.operationId, null)
                } else {
                    val transaction =
                        remote.readTransaction(local.budgetId, local.recordId, encryptionPassword)
                            ?: throw BudgetSyncProtocolException("Committed update is missing its remote transaction")
                    repository.markWriteCommitted(
                        local.operationId,
                        transaction.toRemoteRecord(local.budgetId, generation),
                    )
                }
                WriteOutcome.COMMITTED
            }

            RemoteOperationStatus.CONFLICT -> {
                applyConflict(local, remoteResult, generation, encryptionPassword)
            }

            RemoteOperationStatus.REJECTED -> {
                if (remoteResult.errorCode == "discarded-by-user") {
                    repository.discardWrite(local.operationId)
                } else {
                    repository.markWriteRejected(
                        local.operationId,
                        remoteResult.errorCode?.safeCode() ?: "remote-rejected",
                    )
                }
                WriteOutcome.REJECTED
            }
        }
    }

    /** A conflict waits for the user, except a delete of a transaction Actual no longer has: both agree, so it is done. */
    private suspend fun applyConflict(
        local: OutboxOperationEntity,
        remoteResult: RemoteOperationResult,
        generation: String,
        encryptionPassword: String?,
    ): WriteOutcome {
        val transaction = remote.readTransaction(local.budgetId, local.recordId, encryptionPassword)
        if (transaction == null && local.action == "DELETE") {
            repository.markWriteCommitted(local.operationId, null)
            return WriteOutcome.COMMITTED
        }
        repository.markWriteConflict(
            operationId = local.operationId,
            errorCode =
                encodeLocalWriteConflictDetails(
                    errorCode = remoteResult.errorCode?.safeCode() ?: "remote-conflict",
                    conflictType = remoteResult.conflictType,
                    conflictingFields = remoteResult.conflictingFields,
                ),
            remoteRecord = transaction?.toRemoteRecord(local.budgetId, generation),
        )
        return WriteOutcome.CONFLICTED
    }

    /**
     * Runs one remote step of sending [operationId]. A failure comes back as the result, except cancellation, which
     * first leaves the write uncertain under [cancelledCode] so it is checked again rather than sent twice.
     */
    private suspend fun <T> attempt(
        operationId: String,
        cancelledCode: String,
        step: suspend () -> T,
    ): Result<T> =
        try {
            syncStep(step)
        } catch (error: CancellationException) {
            withContext(NonCancellable) {
                runCatching { repository.markWriteUncertain(operationId, cancelledCode) }
            }
            throw error
        }
}

private fun RemoteTransactionRecord.toRemoteRecord(
    budgetId: String,
    generation: String,
): RemoteBudgetRecord =
    RemoteBudgetRecord(
        budgetId = budgetId,
        recordType = "transaction",
        recordId = transactionId,
        revision = revision,
        bodyJson = bodyJson,
        generation = generation,
        recordDate = projection.recordDate,
        accountId = projection.accountId,
        categoryId = projection.categoryId,
        payeeId = projection.payeeId,
        amountMinor = projection.amountMinor,
        budgetMonth = projection.budgetMonth,
        displayMetadata = displayMetadata,
    )
