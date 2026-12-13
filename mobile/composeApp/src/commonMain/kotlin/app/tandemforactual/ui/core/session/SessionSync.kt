package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.api.client.readServerCapabilities
import app.tandemforactual.api.client.refreshLocalServer
import app.tandemforactual.api.client.setLocalServerUrl
import app.tandemforactual.api.client.useExternalServerAfterLocalFailure
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.data.store.BudgetSyncProtocolException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countVisibleRecords
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.data.store.retryUncertainWrite
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.hasPendingTransactionDependency
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.core.session.planning.tidyReceiptPhotos
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budgets_load_failed
import app.tandemforactual.ui.generated.resources.session_budgets_load_failed_address
import app.tandemforactual.ui.generated.resources.session_credential_expired
import app.tandemforactual.ui.generated.resources.session_local_server_invalid
import app.tandemforactual.ui.generated.resources.session_saved_budget
import app.tandemforactual.ui.generated.resources.session_saved_budget_currency
import app.tandemforactual.ui.generated.resources.session_sync_failed
import app.tandemforactual.ui.generated.resources.session_sync_failed_saved_copy
import app.tandemforactual.ui.generated.resources.session_sync_open_budget_first
import app.tandemforactual.ui.generated.resources.session_sync_other_account
import app.tandemforactual.ui.generated.resources.session_sync_read_failed
import app.tandemforactual.ui.generated.resources.session_sync_storage_unavailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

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
    val boundStorage = storage
    if (boundStorage == null) {
        presentSync(background, syncPresentation.failed(uiText(Res.string.session_sync_storage_unavailable)))
        return null
    }
    if (boundStorage.budgetId.let { it != null && it != budgetId }) {
        presentSync(background, syncPresentation.failed(uiText(Res.string.session_sync_open_budget_first)))
        return null
    }

    if (!encryptionPassword.isNullOrBlank()) scheduleActionEncryptionPasswords[budgetId] = encryptionPassword
    if (!isCurrentIdentityCacheOwner()) {
        presentSync(
            background,
            syncPresentation.failed(
                uiText(Res.string.session_sync_other_account),
                IDENTITY_MISMATCH_ERROR_CODE,
            ),
        )
        return null
    }
    val budgetQueueRestored = budgetQueue.restoreBudgetReorderQueue()
    if (budgetQueueRestored && retryQueuedBudgetMutations && !encryptionPassword.isNullOrBlank()) {
        budgetQueue.retryQueuedBudgetReorders(budgetId, encryptionPassword)
    }
    if (!background) {
        syncCompleteBudgetId = null
        syncedTransactionCount = 0
        lastSyncSummary = null
    }
    val coordinator = boundStorage.coordinator
    val localRepository = boundStorage.repository

    // Keep an earlier error visible while retrying; clear it only when the retry succeeds.
    presentSync(background, syncPresentation.begin())
    try {
        val summary =
            apiClient.withExclusiveSession {
                val sendWrites = sendQueuedWrites && !budgetQueue.hasPendingTransactionDependency(budgetId)
                withContext(Dispatchers.Default) {
                    coordinator.synchronize(budgetId, encryptionPassword, sendWrites, reconcileUncertainOperationId)
                }
            }
        return finishSuccessfulSync(
            budgetId,
            encryptionPassword,
            summary,
            localRepository,
            budgetQueueRestored,
            retryQueuedBudgetMutations,
            background,
        )
    } catch (error: CancellationException) {
        throw error
    } catch (error: BudgetSyncRemoteException) {
        reportRemoteSyncFailure(background, error)
        return null
    } catch (error: TandemApiException) {
        reportApiSyncFailure(background, error)
        return null
    } catch (error: BudgetSyncProtocolException) {
        isServerReachable = true
        presentSync(background, syncPresentation.failed(uiText(Res.string.session_sync_read_failed)))
        return null
    } catch (error: Exception) {
        reportUnexpectedSyncFailure(background)
        return null
    } finally {
        if (syncPresentation.isSyncing) syncPresentation = syncPresentation.stopped()
    }
}

private fun TandemMobileSession.presentSync(
    background: Boolean,
    next: SyncPresentationState,
) {
    if (!background || (next.error == null && !next.isSyncing && syncPresentation.error != null)) {
        syncPresentation = next
    }
}

private suspend fun TandemMobileSession.finishSuccessfulSync(
    budgetId: String,
    encryptionPassword: String?,
    summary: BudgetSyncSummary,
    localRepository: LocalBudgetRepository,
    budgetQueueRestored: Boolean,
    retryQueuedBudgetMutations: Boolean,
    background: Boolean,
): BudgetSyncSummary {
    isServerReachable = true
    refreshServerCapabilities()
    schedules.retryQueuedScheduleActions()
    lastSyncSummary = summary
    val transactionCount = localRepository.countVisibleRecords(budgetId, "transaction").coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    if (!background) syncPresentation = syncPresentation.saving(transactionCount)
    when {
        !background || summary.changedAnything() -> loadLocalRecords(budgetId)
        isObservedBudget(budgetId) -> localSyncState = localRepository.readSyncState(budgetId)
    }
    if (!background || isObservedBudget(budgetId)) {
        syncedTransactionCount = transactionCount
        syncCompleteBudgetId = budgetId
    }
    budgetPasswordRejection = null
    presentSync(background, syncPresentation.succeeded())
    if (budgetQueueRestored) {
        budgetQueue.updateBudgetReorderQueue { it.clearCompletedVisibilityOverrides(budgetId) }
        if (retryQueuedBudgetMutations) budgetQueue.retryQueuedBudgetReorders(budgetId, encryptionPassword)
    }
    receiptPhotoRemovalMessage(tidyReceiptPhotos(budgetId, readOnlyMode))?.let(::reportBudgetActionMessage)
    planning.sync(budgetId)
    return summary
}

private fun BudgetSyncSummary.changedAnything(): Boolean =
    fullSnapshotApplied || changesApplied > 0 || writesCommitted + writesConflicted + writesRejected + writesUncertain > 0

private fun TandemMobileSession.reportRemoteSyncFailure(
    background: Boolean,
    error: BudgetSyncRemoteException,
) {
    isServerReachable = error.indicatesTandemReachable()
    isUsingLocalServer = apiClient.isUsingLocalServer
    budgetPasswordRejection = error.errorCode.takeIf { it in BUDGET_PASSWORD_ERROR_CODES }
    presentSync(
        background,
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
    background: Boolean,
    error: TandemApiException,
) {
    isServerReachable = error.errorCode != "address_unreachable"
    isUsingLocalServer = apiClient.isUsingLocalServer
    budgetPasswordRejection = error.errorCode.takeIf { it in BUDGET_PASSWORD_ERROR_CODES }
    presentSync(
        background,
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

private fun TandemMobileSession.reportUnexpectedSyncFailure(background: Boolean) {
    if (apiClient.isUsingLocalServer) {
        apiClient.useExternalServerAfterLocalFailure()
        isUsingLocalServer = false
    }
    presentSync(
        background,
        syncPresentation.failed(
            apiFailureMessage(
                // Unclassified failures can come from local storage or sync processing, not just the network.
                errorCode = "sync-request-failed",
                httpStatus = null,
                context = ApiFailureContext.SYNC,
                fallback = uiText(Res.string.session_sync_failed_saved_copy),
            ),
            "sync-request-failed",
        ),
    )
}

/** Each budget's sync state on this device; an encrypted budget that isn't open keeps its state locked. */
internal suspend fun TandemMobileSession.budgetSyncOverview(openBudgetId: String): List<BudgetSyncOverview> {
    val main = mainStorage?.repository
    return budgets.map { budget ->
        val open = budget.budgetId == openBudgetId
        val writes = if (open) pendingWrites else main?.readPendingWrites(budget.budgetId).orEmpty()
        val sync = if (open) localSyncState else main?.readSyncState(budget.budgetId)
        BudgetSyncOverview(
            budgetId = budget.budgetId,
            name = budget.name,
            open = open,
            locked = budget.isEncrypted && !open,
            lastSyncedAtEpochMs = sync?.lastSyncedAtEpochMs,
            failed = sync?.lastErrorCode != null,
            waiting = writes.count { it.status == "queued" || it.status == "sending" },
            needsReview = writes.count { it.status == "uncertain" || it.status == "conflict" || it.status == "rejected" },
        )
    }
}

/** Sends unconfirmed edits again, then retries bank links that failed and planning sync that's waiting. */
internal suspend fun TandemMobileSession.retryFailedWork(
    budgetId: String,
    encryptionPassword: String?,
) {
    if (refuseWriteInReadOnlyMode()) return
    val localRepository = repository ?: return
    pendingWrites
        .filter { it.budgetId == budgetId && it.status == "uncertain" && it.recordType == "transaction" }
        .forEach { runCatchingExceptCancellation { localRepository.retryUncertainWrite(it.operationId) } }
    synchronize(budgetId, encryptionPassword)
    loadLocalRecords(budgetId)
    if (banking.linkedAccountsForBudget(budgetId).any { it.failure != null }) banking.runBankSync(budgetId, encryptionPassword)
    if (planning.syncStatus.retryable) planning.sync(budgetId)
}

internal suspend fun TandemMobileSession.loadBudgets() {
    budgetError = null
    isLoadingBudgets = true
    try {
        budgets = apiClient.listBudgets()
        budgetCatalogLoaded = true
        budgetCatalogVersion += 1
        isServerReachable = true
        budgetQueue.retryQueuedBudgetReorders()
        schedules.retryQueuedScheduleActions()
    } catch (error: CancellationException) {
        throw error
    } catch (error: TandemApiException) {
        isServerReachable = error.indicatesTandemReachable()
        isUsingLocalServer = apiClient.isUsingLocalServer
        budgetError = error.userFacingMessage(uiText(Res.string.session_budgets_load_failed))
        if (error.errorCode == "invalid_device_credential") {
            apiClient.forgetSession()
            authenticatedDevice = null
            budgets = emptyList()
            credentialStorageError = uiText(Res.string.session_credential_expired)
            clearStoredCredential()
        }
    } catch (error: Exception) {
        isServerReachable = false
        budgetError =
            apiFailureMessage(
                "network-error",
                null,
                ApiFailureContext.SIGN_IN,
                uiText(Res.string.session_budgets_load_failed_address),
            )
    } finally {
        isLoadingBudgets = false
    }
}

internal suspend fun TandemMobileSession.loadCachedBudgets(): List<BudgetCatalogItem> {
    val localRepository = repository ?: return emptyList()
    if (isSigningIn || !isCurrentIdentityCacheOwner()) {
        cachedBudgets = emptyList()
        return emptyList()
    }
    val cached =
        localRepository.findCachedBudgetIds().map { budgetId ->
            val currencyCode = localRepository.readBudgetDisplaySettings(budgetId)?.currencyCode
            BudgetCatalogItem(
                budgetId = budgetId,
                name =
                    sampleBudgetName(budgetId)?.let { getString(it) }
                        ?: currencyCode?.let { getString(Res.string.session_saved_budget_currency, it) }
                        ?: getString(Res.string.session_saved_budget),
                isEncrypted = false,
            )
        }
    cachedBudgets = cached
    return cached
}

internal suspend fun TandemMobileSession.hasCachedBudgetSnapshot(budgetId: String): Boolean =
    budgetId.isNotBlank() &&
        budgetId == budgetId.trim() &&
        isCurrentIdentityCacheOwner() &&
        repository?.hasCachedSnapshot(budgetId) == true

internal suspend fun TandemMobileSession.refreshServerCapabilities(force: Boolean = false) {
    if (!force && nowEpochMillis() - capabilitiesCheckedAtEpochMs < CAPABILITIES_REFRESH_MILLIS) return
    val latest = apiClient.readServerCapabilities() ?: return
    capabilitiesCheckedAtEpochMs = nowEpochMillis()
    if (latest != serverCapabilities) {
        serverCapabilities = latest
        budgetQueue.budgetReorderRetrySignal += 1
    }
}

internal suspend fun TandemMobileSession.configureLocalServer(url: String?): Boolean {
    localServerError = null
    try {
        apiClient.setLocalServerUrl(url)
    } catch (_: TandemApiException) {
        localServerError = uiText(Res.string.session_local_server_invalid)
        isUsingLocalServer = false
        return false
    }
    val stored = apiClient.exportStoredSession()
    isUsingLocalServer = !url.isNullOrBlank() && apiClient.refreshLocalServer()
    if (apiClient.exportStoredSession() != stored) persistCurrentSession()
    return isUsingLocalServer
}
