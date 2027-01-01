package app.tandemforactual.ui.core.session.conflicts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.InvalidLocalWriteException
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteOperationStatus
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.retryRejectedCreate
import app.tandemforactual.data.store.retryUncertainWrite
import app.tandemforactual.data.store.serverReasonFor
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.DISCARDED_BY_USER_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_NOT_FOUND_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.RESTORE_ACTION
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.ApiFailureContext
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.ConflictResolutionFeedback
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.apiFailureHttpStatus
import app.tandemforactual.ui.core.session.apiFailureMessage
import app.tandemforactual.ui.core.session.budget.discardWaitingBudgetMutation
import app.tandemforactual.ui.core.session.budget.discardedWith
import app.tandemforactual.ui.core.session.budget.mayBeInActual
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.core.session.conflicts.ConflictController
import app.tandemforactual.ui.core.session.conflicts.ConflictResolutionSync
import app.tandemforactual.ui.core.session.conflicts.RepositoryConflictResolutionStore
import app.tandemforactual.ui.core.session.conflicts.TransactionConflictResolution
import app.tandemforactual.ui.core.session.discardOperation
import app.tandemforactual.ui.core.session.discardedPendingWriteMessage
import app.tandemforactual.ui.core.session.notOwnerMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_check_change_failed
import app.tandemforactual.ui.generated.resources.session_check_no_longer_waiting
import app.tandemforactual.ui.generated.resources.session_check_status_failed
import app.tandemforactual.ui.generated.resources.session_check_status_local_failed
import app.tandemforactual.ui.generated.resources.session_conflict_decision_saving
import app.tandemforactual.ui.generated.resources.session_conflict_no_longer_needs_review
import app.tandemforactual.ui.generated.resources.session_conflict_storage_unavailable
import app.tandemforactual.ui.generated.resources.session_conflict_unconfirmed
import app.tandemforactual.ui.generated.resources.session_discard_no_longer_waiting
import app.tandemforactual.ui.generated.resources.session_discard_started_syncing
import app.tandemforactual.ui.generated.resources.session_discard_still_uncertain
import app.tandemforactual.ui.generated.resources.session_discard_unconfirmed
import app.tandemforactual.ui.generated.resources.session_discard_unconfirmed_change
import app.tandemforactual.ui.generated.resources.session_discard_unconfirmed_sign_in
import app.tandemforactual.ui.generated.resources.session_discard_verify_failed
import app.tandemforactual.ui.generated.resources.session_read_only_mode_short
import app.tandemforactual.ui.generated.resources.session_sync_other_account

/** Edits that conflict with Actual or whose result is uncertain: resolving, discarding, retrying and checking their status. */
internal class ConflictController(
    private val host: SessionHost,
) {
    private val uncertainCheck = UncertainWriteCheck()

    private val resolutionSync =
        object : ConflictResolutionSync {
            override suspend fun confirmConflictWithServer(
                budgetId: String,
                operationId: String,
                encryptionPassword: String?,
            ): Boolean = this@ConflictController.confirmConflictWithServer(budgetId, operationId, encryptionPassword)

            override suspend fun synchronize(
                budgetId: String,
                encryptionPassword: String?,
                retryQueuedBudgetMutations: Boolean,
            ): BudgetSyncSummary? =
                host.synchronize(
                    budgetId = budgetId,
                    encryptionPassword = encryptionPassword,
                    retryQueuedBudgetMutations = retryQueuedBudgetMutations,
                )
        }

    suspend fun confirmConflictWithServer(
        budgetId: String,
        operationId: String,
        encryptionPassword: String?,
    ): Boolean {
        serverConfirmedConflictOperationId = null
        host.synchronize(
            budgetId = budgetId,
            encryptionPassword = encryptionPassword,
            sendQueuedWrites = false,
            retryQueuedBudgetMutations = false,
        ) ?: return false
        val operation = host.repository?.findWrite(operationId)
        val confirmed = operation?.status == CONFLICT_STATUS
        if (confirmed) serverConfirmedConflictOperationId = operationId
        return confirmed
    }

    suspend fun resolveConflict(
        budgetId: String,
        operationId: String,
        keepDeviceVersion: Boolean,
        encryptionPassword: String?,
        reviewedRevision: String,
    ) {
        host.clearTransactionWriteMessage()
        val localRepository = host.repository
        when {
            host.refuseWriteInReadOnlyMode() -> {
                reportConflictResolution(operationId, host.transactionWriteMessage ?: uiText(Res.string.session_read_only_mode_short))
            }

            host.isSavingTransaction -> {
                reportConflictResolution(operationId, uiText(Res.string.session_conflict_decision_saving))
            }

            localRepository == null -> {
                reportConflictResolution(operationId, uiText(Res.string.session_conflict_storage_unavailable))
            }

            localRepository.findWrite(operationId)?.status != CONFLICT_STATUS -> {
                reportConflictResolution(operationId, uiText(Res.string.session_conflict_no_longer_needs_review))
                host.loadLocalRecords(budgetId)
            }

            else -> {
                resolveAndReport(budgetId, operationId) {
                    TransactionConflictResolution(
                        store = RepositoryConflictResolutionStore(localRepository),
                        sync = resolutionSync,
                        nowEpochMillis = host.nowEpochMillis,
                    ).resolveOutcome(budgetId, operationId, keepDeviceVersion, encryptionPassword, reviewedRevision)
                }
            }
        }
    }

    private suspend fun resolveAndReport(
        budgetId: String,
        operationId: String,
        resolve: suspend () -> ConflictResolutionOutcome,
    ) {
        host.markSavingTransaction(true)
        try {
            recoverExpected(
                {
                    val outcome = resolve()
                    reportConflictResolution(operationId, outcome.message, saved = outcome.saved)
                    host.loadLocalRecords(budgetId)
                },
                {
                    reportConflictResolution(operationId, uiText(Res.string.session_conflict_unconfirmed))
                    host.loadLocalRecords(budgetId)
                },
            )
        } finally {
            host.markSavingTransaction(false)
        }
    }

    suspend fun discardWrite(
        budgetId: String,
        operationId: String,
        encryptionPassword: String? = null,
    ) {
        host.reportTransactionWriteMessage(null)
        uncertainCheck.clear()
        if (host.refuseWriteInReadOnlyMode()) return
        val localRepository = host.repository ?: return
        val operation = localRepository.findWrite(operationId)
        // The server can't confirm anything about a budget it no longer has.
        val confirmable = budgetId !in host.replacedBudgets && operation?.recordType !in LOCALLY_DISCARDED_RECORDS
        val uncertain = confirmable && operation?.status == UNCERTAIN_STATUS
        when {
            host.writeLock.serverReasonFor(operation?.budgetId ?: budgetId) != null -> {
                host.reportTransactionWriteMessage(uiText(Res.string.session_sync_other_account))
            }

            operation != null && host.discardTakesSavedChange(operation) -> {
                host.keepSavedChange(budgetId)
            }

            operation != null && uncertain && operation.recordType == TRANSACTION_RECORD -> {
                discardUncertainTransactionWrite(budgetId, operationId, encryptionPassword, localRepository, operation)
            }

            uncertain -> {
                uncertainCheck.fail(operationId, uiText(Res.string.session_discard_unconfirmed_change))
            }

            else -> {
                host.discardWaitingWrite(budgetId, operationId, encryptionPassword, localRepository, operation)
            }
        }
    }

    private suspend fun discardUncertainTransactionWrite(
        budgetId: String,
        operationId: String,
        encryptionPassword: String?,
        localRepository: LocalBudgetRepository,
        operation: OutboxOperationEntity,
    ) {
        val coordinator = host.syncCoordinator
        if (coordinator == null || !host.isCurrentIdentityCacheOwner()) {
            uncertainCheck.fail(operationId, host.notOwnerMessage(uiText(Res.string.session_discard_unconfirmed_sign_in)))
            uncertainCheck.operation = operation
            uncertainCheck.operationId = operationId
            return
        }
        host.markSavingTransaction(true)
        try {
            recoverExpected(
                {
                    val result = host.sendForBudget(budgetId) { coordinator.discardUncertainWrite(budgetId, operationId) }
                    if (result.status == RemoteOperationStatus.REJECTED && result.errorCode == DISCARDED_BY_USER_ERROR_CODE) {
                        host.loadLocalRecords(budgetId)
                        uncertainCheck.operation = localRepository.findWrite(operationId)
                        uncertainCheck.operationId = operationId
                        host.reportTransactionWriteMessage(discardedPendingWriteMessage(UNCERTAIN_STATUS))
                        return
                    }
                    val summary =
                        host.synchronize(
                            budgetId = budgetId,
                            encryptionPassword = encryptionPassword,
                            sendQueuedWrites = false,
                            reconcileUncertainOperationId = operationId,
                        )
                    uncertainCheck.operation = localRepository.findWrite(operationId)
                    uncertainCheck.operationId = operationId
                    if (uncertainCheck.operation?.status == UNCERTAIN_STATUS) {
                        uncertainCheck.fail(
                            operationId,
                            if (summary == null) {
                                uiText(Res.string.session_discard_unconfirmed)
                            } else {
                                uiText(Res.string.session_discard_still_uncertain)
                            },
                        )
                    }
                },
                {
                    uncertainCheck.operation = localRepository.findWrite(operationId)
                    uncertainCheck.operationId = operationId
                    uncertainCheck.fail(operationId, uiText(Res.string.session_discard_unconfirmed))
                    host.loadLocalRecords(budgetId)
                },
            )
        } finally {
            host.markSavingTransaction(false)
        }
    }

    suspend fun retryUncertainWrite(
        budgetId: String,
        operationId: String,
        encryptionPassword: String?,
    ) {
        host.reportTransactionWriteMessage(null)
        uncertainCheck.clear()
        if (host.refuseWriteInReadOnlyMode()) return
        val localRepository = host.repository ?: return
        val waiting =
            when (localRepository.findWrite(operationId)?.status) {
                UNCERTAIN_STATUS -> requeued { localRepository.retryUncertainWrite(operationId) }
                REJECTED_STATUS -> requeued { localRepository.retryRejectedCreate(operationId) }
                QUEUED_STATUS -> true
                else -> false
            }
        if (waiting) {
            host.synchronize(budgetId, encryptionPassword)
        } else {
            host.reportTransactionWriteMessage(uiText(Res.string.session_discard_no_longer_waiting))
        }
        host.loadLocalRecords(budgetId)
    }

    suspend fun checkUncertainWriteStatus(
        budgetId: String,
        operationId: String,
        encryptionPassword: String?,
    ) {
        if (host.isSyncing) return
        uncertainCheck.clear()
        val summary =
            host.synchronize(
                budgetId = budgetId,
                encryptionPassword = encryptionPassword,
                sendQueuedWrites = false,
                reconcileUncertainOperationId = operationId,
            )
        if (summary == null) {
            uncertainCheck.operationId = operationId
            uncertainCheck.fail(operationId, host.syncError ?: uiText(Res.string.session_check_change_failed))
            return
        }

        uncertainCheck.operationId = operationId
        summary.operationStatusErrorCode?.takeIf { it != OPERATION_NOT_FOUND_ERROR_CODE }?.let { statusErrorCode ->
            uncertainCheck.fail(
                operationId,
                apiFailureMessage(
                    errorCode = statusErrorCode,
                    httpStatus = apiFailureHttpStatus(statusErrorCode, null),
                    context = ApiFailureContext.SYNC,
                    fallback = uiText(Res.string.session_check_status_failed),
                ),
            )
        }
        recoverExpected(
            {
                uncertainCheck.operation = host.repository?.findWrite(operationId)
                if (uncertainCheck.operation == null) {
                    uncertainCheck.fail(operationId, uiText(Res.string.session_check_no_longer_waiting))
                }
            },
            { uncertainCheck.fail(operationId, uiText(Res.string.session_check_status_local_failed)) },
        )
    }

    fun clearConflictResolutionFeedback() {
        conflictResolutionFeedback = null
    }

    private fun reportConflictResolution(
        operationId: String,
        message: UiText,
        saved: Boolean = false,
    ) {
        host.reportTransactionWriteMessage(message)
        conflictResolutionFeedback = ConflictResolutionFeedback(operationId, message, saved)
    }

    var conflictResolutionFeedback by mutableStateOf<ConflictResolutionFeedback?>(null)
        private set

    var serverConfirmedConflictOperationId by mutableStateOf<String?>(null)
        private set

    /** Set the moment a retry, discard or conflict decision is asked for, so a second tap waits for the first. */
    var writeInFlight = false

    val checkedWriteOperation: OutboxOperationEntity? get() = uncertainCheck.operation

    val checkedWriteOperationId: String? get() = uncertainCheck.operationId

    val uncertainWriteCheckError: UiText? get() = uncertainCheck.error

    val uncertainWriteCheckErrorOperationId: String? get() = uncertainCheck.errorOperationId

    /** Clears the message about the last conflict resolution. */
    fun clearFeedback() {
        conflictResolutionFeedback = null
        serverConfirmedConflictOperationId = null
    }

    /** Forgets everything about the open budget's conflicts, for sign-out or switching budgets. */
    fun reset() {
        uncertainCheck.clear()
        clearFeedback()
    }
}

private suspend fun SessionHost.discardWaitingWrite(
    budgetId: String,
    operationId: String,
    encryptionPassword: String?,
    localRepository: LocalBudgetRepository,
    operation: OutboxOperationEntity?,
) {
    val budgetMutation = operation?.recordType == BUDGET_MUTATION_RECORD
    val removedMessage = removedMessage(operation, localRepository)
    when {
        budgetMutation && !budgetQueue.restoreBudgetReorderQueue() -> {
            reportTransactionWriteMessage(uiText(Res.string.session_discard_verify_failed))
        }

        budgetMutation && operation.status == QUEUED_STATUS -> {
            discardQueuedBudgetMutation(budgetId, operation, encryptionPassword, localRepository)
        }

        !localRepository.discardIfWaiting(operationId, evenIfApplied = budgetId in replacedBudgets) -> {
            loadLocalRecords(budgetId)
            reportTransactionWriteMessage(DISCARD_STARTED_SYNCING_MESSAGE)
        }

        else -> {
            if (budgetMutation) {
                budgetQueue.updateBudgetReorderQueue { it.discardOperation(operationId) }
                if (operation.status != UNCERTAIN_STATUS) budgetQueue.retryQueuedBudgetReorders()
            }
            if (operation?.recordType == SCHEDULE_ACTION_RECORD) schedules.refreshScheduleActionQueue(budgetId)
            if (operation?.isRestore() == true) {
                synchronize(budgetId, encryptionPassword, retryQueuedBudgetMutations = false, background = true)
            }
            loadLocalRecords(budgetId)
            reportTransactionWriteMessage(removedMessage)
        }
    }
}

/** A budget change still waiting to sync goes with the changes that need it, unless Actual may already have it. */
private suspend fun SessionHost.discardQueuedBudgetMutation(
    budgetId: String,
    operation: OutboxOperationEntity,
    encryptionPassword: String?,
    localRepository: LocalBudgetRepository,
) {
    val removedMessage = removedMessage(operation, localRepository)
    val block = budgetQueue.discardWaitingBudgetMutation(localRepository, operation.operationId)
    if (block == null) {
        budgetQueue.retryQueuedBudgetReorders()
        if (operation.isRestore()) synchronize(budgetId, encryptionPassword, retryQueuedBudgetMutations = false, background = true)
    }
    loadLocalRecords(budgetId)
    reportTransactionWriteMessage(block?.let { uiText(it.message) } ?: removedMessage)
}

/** What to say once [operation] is removed; read before removing it, while the queue still knows how far it got. */
private suspend fun SessionHost.removedMessage(
    operation: OutboxOperationEntity?,
    repository: LocalBudgetRepository,
): UiText {
    val dropped = operation?.let { budgetQueue.discardedWith(it.operationId) }.orEmpty().mapNotNull { repository.findWrite(it.operationId) }
    val mayBeInActual = operation != null && budgetQueue.mayBeInActual(operation, dropped)
    return discardedPendingWriteMessage(if (mayBeInActual) UNCERTAIN_STATUS else operation?.status)
}

/**
 * Undo of a delete. A delete with its undo already queued skips its refresh, so dropping the undo refreshes to show the
 * delete.
 */
private fun OutboxOperationEntity.isRestore(): Boolean =
    (recordType == BUDGET_MUTATION_RECORD && action == BudgetReorderKind.RESTORE_CATEGORY.name) ||
        (recordType == SCHEDULE_ACTION_RECORD && action == RESTORE_ACTION)

private suspend fun LocalBudgetRepository.discardIfWaiting(
    operationId: String,
    evenIfApplied: Boolean,
): Boolean =
    try {
        discardWrite(operationId, evenIfApplied)
        true
    } catch (_: NoSuchElementException) {
        false
    } catch (_: InvalidLocalWriteException) {
        false
    }

private suspend fun requeued(retry: suspend () -> Unit): Boolean =
    try {
        retry()
        true
    } catch (_: NoSuchElementException) {
        false
    } catch (_: InvalidLocalWriteException) {
        false
    }

private val LOCALLY_DISCARDED_RECORDS = setOf(BUDGET_MUTATION_RECORD, SCHEDULE_ACTION_RECORD)

private val DISCARD_STARTED_SYNCING_MESSAGE = uiText(Res.string.session_discard_started_syncing)
