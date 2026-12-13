package app.tandemforactual.ui.core.session.conflicts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.InvalidLocalWriteException
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.retryUncertainWrite
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.ApiFailureContext
import app.tandemforactual.ui.core.session.ConflictResolutionFeedback
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.apiFailureHttpStatus
import app.tandemforactual.ui.core.session.apiFailureMessage
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.core.session.conflicts.ConflictController
import app.tandemforactual.ui.core.session.conflicts.ConflictResolutionSync
import app.tandemforactual.ui.core.session.conflicts.RepositoryConflictResolutionStore
import app.tandemforactual.ui.core.session.conflicts.TransactionConflictResolution
import app.tandemforactual.ui.core.session.discardOperation
import app.tandemforactual.ui.core.session.discardedPendingWriteMessage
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
import kotlinx.coroutines.CancellationException

/** Edits that conflict with Actual or whose result is uncertain: resolving, discarding, retrying and checking their status. */
internal class ConflictController(
    private val host: SessionHost,
) {
    suspend fun confirmConflictWithServer(
        budgetId: String,
        operationId: String,
        encryptionPassword: String?,
    ): Boolean {
        serverConfirmedConflictOperationId = null
        val summary =
            host.synchronize(
                budgetId = budgetId,
                encryptionPassword = encryptionPassword,
                sendQueuedWrites = false,
                retryQueuedBudgetMutations = false,
            ) ?: return false
        val operation = host.repository?.readPendingWrites(budgetId)?.firstOrNull { it.operationId == operationId }
        if (operation?.status != "conflict") return false
        serverConfirmedConflictOperationId = operationId
        return true
    }

    suspend fun resolveConflict(
        budgetId: String,
        operationId: String,
        keepDeviceVersion: Boolean,
        encryptionPassword: String?,
        reviewedRevision: String,
    ) {
        host.clearTransactionWriteMessage()
        if (host.refuseWriteInReadOnlyMode()) {
            reportConflictResolution(operationId, host.transactionWriteMessage ?: uiText(Res.string.session_read_only_mode_short))
            return
        }
        if (host.isSavingTransaction) {
            reportConflictResolution(
                operationId,
                uiText(Res.string.session_conflict_decision_saving),
            )
            return
        }
        val localRepository = host.repository
        if (localRepository == null) {
            reportConflictResolution(operationId, uiText(Res.string.session_conflict_storage_unavailable))
            return
        }
        val operation = localRepository.readPendingWrites(budgetId).firstOrNull { it.operationId == operationId }
        if (operation == null || operation.status != "conflict") {
            reportConflictResolution(operationId, uiText(Res.string.session_conflict_no_longer_needs_review))
            host.loadLocalRecords(budgetId)
            return
        }
        host.markSavingTransaction(true)
        try {
            val workflow =
                TransactionConflictResolution(
                    store = RepositoryConflictResolutionStore(localRepository),
                    sync =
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
                        },
                    nowEpochMillis = host.nowEpochMillis,
                )
            reportConflictResolution(
                operationId,
                workflow.resolve(budgetId, operationId, keepDeviceVersion, encryptionPassword, reviewedRevision),
                saved = true,
            )
            host.loadLocalRecords(budgetId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            reportConflictResolution(
                operationId,
                uiText(Res.string.session_conflict_unconfirmed),
            )
            host.loadLocalRecords(budgetId)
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
        clearUncertainWriteCheck()
        if (host.refuseWriteInReadOnlyMode()) return
        val localRepository = host.repository ?: return
        val operation = localRepository.findWrite(operationId)
        if (operation?.status == "uncertain" && operation.recordType != "budget-mutation") {
            if (operation.recordType != "transaction") {
                uncertainWriteCheckError = uiText(Res.string.session_discard_unconfirmed_change)
                uncertainWriteCheckErrorOperationId = operationId
                return
            }
            discardUncertainTransactionWrite(budgetId, operationId, encryptionPassword, localRepository, operation)
            return
        }
        if (operation?.recordType == "budget-mutation" && !host.budgetQueue.restoreBudgetReorderQueue()) {
            host.reportTransactionWriteMessage(uiText(Res.string.session_discard_verify_failed))
            return
        }
        val discarded =
            try {
                localRepository.discardWrite(operationId)
                true
            } catch (_: NoSuchElementException) {
                false
            } catch (_: InvalidLocalWriteException) {
                false
            }
        if (!discarded) {
            host.loadLocalRecords(budgetId)
            host.reportTransactionWriteMessage(DISCARD_STARTED_SYNCING_MESSAGE)
            return
        }
        if (operation?.recordType == "budget-mutation") {
            host.budgetQueue.updateBudgetReorderQueue { it.discardOperation(operationId) }
            if (operation.status != "uncertain") host.budgetQueue.retryQueuedBudgetReorders()
        }
        host.loadLocalRecords(budgetId)
        host.reportTransactionWriteMessage(discardedPendingWriteMessage(operation?.status))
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
            uncertainWriteCheckError =
                uiText(Res.string.session_discard_unconfirmed_sign_in)
            uncertainWriteCheckErrorOperationId = operationId
            checkedWriteOperation = operation
            checkedWriteOperationId = operationId
            return
        }
        host.markSavingTransaction(true)
        try {
            val result =
                host.apiClient.withExclusiveSession {
                    coordinator.discardUncertainWrite(
                        budgetId,
                        operationId,
                    )
                }
            if (result.status == app.tandemforactual.data.store.RemoteOperationStatus.REJECTED &&
                result.errorCode == "discarded-by-user"
            ) {
                host.loadLocalRecords(budgetId)
                checkedWriteOperation = localRepository.findWrite(operationId)
                checkedWriteOperationId = operationId
                host.reportTransactionWriteMessage(discardedPendingWriteMessage("uncertain"))
                return
            }

            val summary =
                host.synchronize(
                    budgetId = budgetId,
                    encryptionPassword = encryptionPassword,
                    sendQueuedWrites = false,
                    reconcileUncertainOperationId = operationId,
                )
            checkedWriteOperation = localRepository.findWrite(operationId)
            checkedWriteOperationId = operationId
            if (checkedWriteOperation?.status == "uncertain") {
                uncertainWriteCheckError =
                    if (summary == null) {
                        uiText(Res.string.session_discard_unconfirmed)
                    } else {
                        uiText(Res.string.session_discard_still_uncertain)
                    }
                uncertainWriteCheckErrorOperationId = operationId
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            checkedWriteOperation = localRepository.findWrite(operationId)
            checkedWriteOperationId = operationId
            uncertainWriteCheckError =
                uiText(Res.string.session_discard_unconfirmed)
            uncertainWriteCheckErrorOperationId = operationId
            host.loadLocalRecords(budgetId)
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
        clearUncertainWriteCheck()
        if (host.refuseWriteInReadOnlyMode()) return
        val localRepository = host.repository ?: return
        val waiting =
            when (localRepository.findWrite(operationId)?.status) {
                "uncertain" -> requeueUncertainWrite(localRepository, operationId)
                "queued" -> true
                else -> false
            }
        if (!waiting) {
            host.reportTransactionWriteMessage(uiText(Res.string.session_discard_no_longer_waiting))
            host.loadLocalRecords(budgetId)
            return
        }
        host.synchronize(budgetId, encryptionPassword)
        host.loadLocalRecords(budgetId)
    }

    private suspend fun requeueUncertainWrite(
        localRepository: LocalBudgetRepository,
        operationId: String,
    ): Boolean =
        try {
            localRepository.retryUncertainWrite(operationId)
            true
        } catch (_: NoSuchElementException) {
            false
        } catch (_: InvalidLocalWriteException) {
            false
        }

    suspend fun checkUncertainWriteStatus(
        budgetId: String,
        operationId: String,
        encryptionPassword: String?,
    ) {
        if (host.isSyncing) return
        clearUncertainWriteCheck()
        val summary =
            host.synchronize(
                budgetId = budgetId,
                encryptionPassword = encryptionPassword,
                sendQueuedWrites = false,
                reconcileUncertainOperationId = operationId,
            )
        if (summary == null) {
            checkedWriteOperationId = operationId
            uncertainWriteCheckError = host.syncError ?: uiText(Res.string.session_check_change_failed)
            uncertainWriteCheckErrorOperationId = operationId
            return
        }

        checkedWriteOperationId = operationId
        summary.operationStatusErrorCode?.takeIf { it != "operation_not_found" }?.let { statusErrorCode ->
            uncertainWriteCheckError =
                apiFailureMessage(
                    errorCode = statusErrorCode,
                    httpStatus = apiFailureHttpStatus(statusErrorCode, null),
                    context = ApiFailureContext.SYNC,
                    fallback = uiText(Res.string.session_check_status_failed),
                )
            uncertainWriteCheckErrorOperationId = operationId
        }
        try {
            checkedWriteOperation = host.repository?.findWrite(operationId)
            if (checkedWriteOperation == null) {
                uncertainWriteCheckError = uiText(Res.string.session_check_no_longer_waiting)
                uncertainWriteCheckErrorOperationId = operationId
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            uncertainWriteCheckError = uiText(Res.string.session_check_status_local_failed)
            uncertainWriteCheckErrorOperationId = operationId
        }
    }

    private fun clearUncertainWriteCheck() {
        checkedWriteOperation = null
        checkedWriteOperationId = null
        uncertainWriteCheckError = null
        uncertainWriteCheckErrorOperationId = null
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

    var checkedWriteOperation by mutableStateOf<OutboxOperationEntity?>(null)
        private set

    var checkedWriteOperationId by mutableStateOf<String?>(null)
        private set

    var uncertainWriteCheckError by mutableStateOf<UiText?>(null)
        private set

    var uncertainWriteCheckErrorOperationId by mutableStateOf<String?>(null)
        private set

    /** Clears the message about the last conflict resolution. */
    fun clearFeedback() {
        conflictResolutionFeedback = null
        serverConfirmedConflictOperationId = null
    }

    /** Forgets everything about the open budget's conflicts, for sign-out or switching budgets. */
    fun reset() {
        checkedWriteOperation = null
        checkedWriteOperationId = null
        uncertainWriteCheckError = null
        uncertainWriteCheckErrorOperationId = null
        conflictResolutionFeedback = null
        serverConfirmedConflictOperationId = null
    }
}

private val DISCARD_STARTED_SYNCING_MESSAGE = uiText(Res.string.session_discard_started_syncing)
