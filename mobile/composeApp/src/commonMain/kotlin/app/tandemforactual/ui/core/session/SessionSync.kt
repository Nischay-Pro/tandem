package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.useExternalServerAfterLocalFailure
import app.tandemforactual.data.store.BudgetSyncProtocolException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countTransactions
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.IDENTITY_MISMATCH_ERROR_CODE
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.followCopy
import app.tandemforactual.ui.core.session.budget.hasPendingTransactionDependency
import app.tandemforactual.ui.core.session.budget.holdLostWithCopy
import app.tandemforactual.ui.core.session.budget.holdingAfter
import app.tandemforactual.ui.core.session.budget.prepareForSync
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.core.session.planning.adoptTransactionIds
import app.tandemforactual.ui.core.session.planning.tidyReceiptPhotos
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sync_failed
import app.tandemforactual.ui.generated.resources.session_sync_failed_saved_copy
import app.tandemforactual.ui.generated.resources.session_sync_open_budget_first
import app.tandemforactual.ui.generated.resources.session_sync_other_account
import app.tandemforactual.ui.generated.resources.session_sync_read_failed
import app.tandemforactual.ui.generated.resources.session_sync_storage_unavailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun TandemMobileSession.synchronizeSerialized(
    budgetId: String,
    encryptionPassword: String?,
    sendQueuedWrites: Boolean,
    reconcileUncertainOperationId: String?,
    retryQueuedBudgetMutations: Boolean,
    background: Boolean,
): BudgetSyncSummary? {
    if (isSigningOut || isDemoBudgetId(budgetId)) return null
    if (encryptedStorageMissing(budgetId)) return null
    val boundStorage = syncableStorage(budgetId, encryptionPassword, background) ?: return null
    val budgetQueueRestored = budgetQueue.restoreBudgetReorderQueue()
    // Before anything is sent, as the sync itself sends what the copy holds, and it may fail partway.
    if (budgetQueueRestored && retryQueuedBudgetMutations) {
        budgetQueue.followCopy(budgetId)
        budgetQueue.prepareForSync(budgetId, encryptionPassword, background)
    }
    if (!background && isObservedBudget(budgetId)) {
        syncCompleteBudgetId = null
        syncedTransactionCount = 0
        lastSyncSummary = null
    }
    val run = SyncRun(budgetId, encryptionPassword, budgetQueueRestored, retryQueuedBudgetMutations, background)

    // Keep an earlier error visible while retrying; clear it only when the retry succeeds.
    presentSync(budgetId, background, syncPresentation.begin(budgetId))
    return try {
        recoverExpected({ runSync(boundStorage, run, sendQueuedWrites, reconcileUncertainOperationId) }) { error ->
            failSync(budgetId, background, error)
        }
    } finally {
        if (syncPresentation.isSyncing) syncPresentation = syncPresentation.stopped()
    }
}

private class SyncRun(
    val budgetId: String,
    val encryptionPassword: String?,
    val budgetQueueRestored: Boolean,
    val retryQueuedBudgetMutations: Boolean,
    val background: Boolean,
)

private suspend fun TandemMobileSession.syncableStorage(
    budgetId: String,
    encryptionPassword: String?,
    background: Boolean,
): TandemMobileSession.BudgetStorage? {
    val boundStorage = storage
    val refusal =
        when {
            boundStorage == null -> {
                syncPresentation.failed(uiText(Res.string.session_sync_storage_unavailable))
            }

            boundStorage.budgetId.let { it != null && it != budgetId } -> {
                syncPresentation.failed(uiText(Res.string.session_sync_open_budget_first))
            }

            else -> {
                if (!encryptionPassword.isNullOrBlank()) scheduleActionEncryptionPasswords[budgetId] = encryptionPassword
                if (isCurrentIdentityCacheOwner()) {
                    null
                } else if (!settingsReadable()) {
                    syncPresentation.failed(uiText(Res.string.session_sync_failed_saved_copy), SYNC_REQUEST_FAILED_ERROR_CODE)
                } else {
                    syncPresentation.failed(uiText(Res.string.session_sync_other_account), IDENTITY_MISMATCH_ERROR_CODE)
                }
            }
        }
    if (refusal != null) presentSync(budgetId, background, refusal)
    return boundStorage.takeIf { refusal == null }
}

private suspend fun TandemMobileSession.runSync(
    boundStorage: TandemMobileSession.BudgetStorage,
    run: SyncRun,
    sendQueuedWrites: Boolean,
    reconcileUncertainOperationId: String?,
): BudgetSyncSummary {
    val confirmedAt = boundStorage.repository.readSyncState(run.budgetId)?.lastSyncedAtEpochMs
    val summary =
        holdingAfter({ if (run.budgetQueueRestored) confirmedAt?.let { budgetQueue.holdLostWithCopy(run.budgetId, it) } }) {
            sendForBudget(run.budgetId) {
                val sendWrites = sendQueuedWrites && !budgetQueue.hasPendingTransactionDependency(run.budgetId)
                withContext(Dispatchers.Default) {
                    boundStorage.coordinator.synchronize(run.budgetId, run.encryptionPassword, sendWrites, reconcileUncertainOperationId)
                }
            }
        }
    return finishSuccessfulSync(run, summary, boundStorage.repository)
}

internal fun TandemMobileSession.reportSyncFailure(
    budgetId: String,
    quiet: Boolean,
    error: Exception,
) {
    when (error) {
        is BudgetSyncRemoteException -> {
            reportRemoteSyncFailure(budgetId, quiet, error)
        }

        is TandemApiException -> {
            reportApiSyncFailure(budgetId, quiet, error)
        }

        is BudgetSyncProtocolException -> {
            isServerReachable = true
            presentSync(budgetId, quiet, syncPresentation.failed(uiText(Res.string.session_sync_read_failed)))
        }

        else -> {
            reportUnexpectedSyncFailure(budgetId, quiet)
        }
    }
}

/** Shows [next] while [budgetId] is the open budget; what another budget's sync does isn't shown on this one. */
internal fun TandemMobileSession.presentSync(
    budgetId: String,
    background: Boolean,
    next: SyncPresentationState,
) {
    if (isObservedBudget(budgetId) && (!background || next.clearsErrorOf(syncPresentation))) {
        syncPresentation = next.copy(budgetId = budgetId)
    }
}

/** A background sync shows its result only when it finished and clears an error still on screen. */
private fun SyncPresentationState.clearsErrorOf(shown: SyncPresentationState): Boolean = error == null && !isSyncing && shown.error != null

private suspend fun TandemMobileSession.finishSuccessfulSync(
    run: SyncRun,
    summary: BudgetSyncSummary,
    localRepository: LocalBudgetRepository,
): BudgetSyncSummary {
    val budgetId = run.budgetId
    val background = run.background
    isServerReachable = true
    replacedBudgets.found(budgetId)
    refreshServerCapabilities()
    schedules.retryQueuedScheduleActions()
    lastSyncSummary = summary
    val transactionCount = localRepository.countTransactions(budgetId).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    if (!background) presentSync(budgetId, background = false, syncPresentation.saving(transactionCount))
    when {
        !background || summary.changedAnything() -> loadLocalRecords(budgetId)
        isObservedBudget(budgetId) -> localSyncState = localRepository.readSyncState(budgetId)
    }
    if (isObservedBudget(budgetId)) {
        syncedTransactionCount = transactionCount
        syncCompleteBudgetId = budgetId
    }
    hiddenSyncFailures -= budgetId
    reportPasswordRejection(budgetId, errorCode = null)
    presentSync(budgetId, background, syncPresentation.succeeded())
    if (run.budgetQueueRestored) {
        budgetQueue.updateBudgetReorderQueue { it.clearCompletedVisibilityOverrides(budgetId) }
        if (run.retryQueuedBudgetMutations) {
            budgetQueue.followCopy(budgetId)
            budgetQueue.retryQueuedBudgetReorders(budgetId, run.encryptionPassword)
        }
    }
    receiptPhotoRemovalMessage(tidyReceiptPhotos(budgetId, readOnlyMode))?.let(::reportBudgetActionMessage)
    settleEarlierCopies(budgetId)
    planning.sync(budgetId)
    if (adoptTransactionIds(budgetId)) planning.sync(budgetId)
    return summary
}

private fun BudgetSyncSummary.changedAnything(): Boolean =
    fullSnapshotApplied || changesApplied > 0 || writesCommitted + writesConflicted + writesRejected + writesUncertain > 0

private fun TandemMobileSession.reportRemoteSyncFailure(
    budgetId: String,
    quiet: Boolean,
    error: BudgetSyncRemoteException,
) {
    isServerReachable = error.indicatesTandemReachable()
    isUsingLocalServer = apiClient.isUsingLocalServer
    reportPasswordRejection(budgetId, error.errorCode)
    presentSync(
        budgetId,
        quiet,
        syncPresentation.failed(
            apiFailureMessage(
                errorCode = error.errorCode,
                httpStatus = error.httpStatus,
                context = ApiFailureContext.SYNC,
                fallback = uiText(Res.string.session_sync_failed),
                host = apiClient.currentServerUrl?.let(::serverAddressHost),
            ),
            error.errorCode,
            error.httpStatus,
        ),
    )
}

private fun TandemMobileSession.reportApiSyncFailure(
    budgetId: String,
    quiet: Boolean,
    error: TandemApiException,
) {
    isServerReachable = error.errorCode != ADDRESS_UNREACHABLE_ERROR_CODE
    isUsingLocalServer = apiClient.isUsingLocalServer
    reportPasswordRejection(budgetId, error.errorCode)
    presentSync(
        budgetId,
        quiet,
        syncPresentation.failed(
            apiFailureMessage(
                error.errorCode,
                error.httpStatus,
                ApiFailureContext.SYNC,
                uiText(Res.string.session_sync_failed),
                apiClient.currentServerUrl?.let(::serverAddressHost),
            ),
            error.errorCode,
            error.httpStatus,
        ),
    )
}

private fun TandemMobileSession.reportUnexpectedSyncFailure(
    budgetId: String,
    quiet: Boolean,
) {
    if (apiClient.isUsingLocalServer) {
        apiClient.useExternalServerAfterLocalFailure()
        isUsingLocalServer = false
    }
    presentSync(
        budgetId,
        quiet,
        syncPresentation.failed(
            apiFailureMessage(
                // Unclassified failures can come from local storage or sync processing, not just the network.
                errorCode = SYNC_REQUEST_FAILED_ERROR_CODE,
                httpStatus = null,
                context = ApiFailureContext.SYNC,
                fallback = uiText(Res.string.session_sync_failed_saved_copy),
            ),
            SYNC_REQUEST_FAILED_ERROR_CODE,
        ),
    )
}

internal const val SYNC_REQUEST_FAILED_ERROR_CODE = "sync-request-failed"
