package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.api.client.readServerCapabilities
import app.tandemforactual.api.client.refreshLocalServer
import app.tandemforactual.api.client.setLocalServerUrl
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.data.store.retryUncertainWrite
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.INVALID_DEVICE_CREDENTIAL_ERROR_CODE
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budgets_load_failed
import app.tandemforactual.ui.generated.resources.session_budgets_load_failed_address
import app.tandemforactual.ui.generated.resources.session_credential_expired
import app.tandemforactual.ui.generated.resources.session_local_server_invalid
import app.tandemforactual.ui.generated.resources.session_saved_budget
import app.tandemforactual.ui.generated.resources.session_saved_budget_currency
import org.jetbrains.compose.resources.getString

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
            waiting = writes.count { it.status == QUEUED_STATUS || it.status == SENDING_STATUS },
            needsReview = writes.count { it.status == UNCERTAIN_STATUS || it.status == CONFLICT_STATUS || it.status == REJECTED_STATUS },
        )
    }
}

internal fun TandemMobileSession.syncComplete(budgetId: String): Boolean = budgetId.isNotEmpty() && syncCompleteBudgetId == budgetId

/** Sends unconfirmed edits again, then retries bank links that failed and planning sync that's waiting. */
internal suspend fun TandemMobileSession.retryFailedWork(
    budgetId: String,
    encryptionPassword: String?,
) {
    if (refuseWriteInReadOnlyMode()) return
    val localRepository = repository ?: return
    pendingWrites
        .filter { it.budgetId == budgetId && it.status == UNCERTAIN_STATUS && it.recordType == TRANSACTION_RECORD }
        .forEach { expectedResult { localRepository.retryUncertainWrite(it.operationId) } }
    synchronize(budgetId, encryptionPassword)
    loadLocalRecords(budgetId)
    if (banking.linkedAccountsForBudget(budgetId).any { it.failure != null }) banking.runBankSync(budgetId, encryptionPassword)
    if (planning.syncStatus.retryable) planning.sync(budgetId)
}

internal suspend fun TandemMobileSession.loadBudgets() {
    budgetError = null
    isLoadingBudgets = true
    try {
        recoverExpected({ loadBudgetCatalog() }) { error -> reportBudgetCatalogFailure(error) }
    } finally {
        isLoadingBudgets = false
    }
}

private suspend fun TandemMobileSession.loadBudgetCatalog() {
    budgets = apiClient.listBudgets()
    budgetCatalogLoaded = true
    replacedBudgets.listed()
    budgetCatalogVersion += 1
    isServerReachable = true
    budgetQueue.retryQueuedBudgetReorders()
    schedules.retryQueuedScheduleActions()
}

private suspend fun TandemMobileSession.reportBudgetCatalogFailure(error: Exception) {
    if (error is TandemApiException) {
        isServerReachable = error.indicatesTandemReachable()
        isUsingLocalServer = apiClient.isUsingLocalServer
        budgetError = error.userFacingMessage(uiText(Res.string.session_budgets_load_failed))
        if (error.errorCode == INVALID_DEVICE_CREDENTIAL_ERROR_CODE) {
            apiClient.forgetSession()
            authenticatedDevice = null
            budgets = emptyList()
            credentialStorageError = uiText(Res.string.session_credential_expired)
            clearStoredCredential()
        }
    } else {
        isServerReachable = false
        budgetError =
            apiFailureMessage(
                NETWORK_ERROR_CODE,
                null,
                ApiFailureContext.SIGN_IN,
                uiText(Res.string.session_budgets_load_failed_address),
            )
    }
}

internal suspend fun TandemMobileSession.loadCachedBudgets(): List<BudgetCatalogItem> {
    val storages = listOfNotNull(mainStorage, budgetStorage)
    if (storages.isEmpty()) return emptyList()
    if (isSigningIn || !isCurrentIdentityCacheOwner()) {
        cachedBudgets = emptyList()
        return emptyList()
    }
    val otherServers = budgetsFromOtherServers().also { otherServerBudgetIds = it }
    val vaults = readSettingsPatiently { vaultsWithUnsentEdits() }
    val saved = storages.flatMap { storage -> storage.repository.findCachedBudgetIds().map { it to storage.repository } }.toMap()
    val cached =
        (saved.keys + vaults).filterNot { it in otherServers }.map { budgetId ->
            val currencyCode = saved[budgetId]?.readBudgetDisplaySettings(budgetId)?.currencyCode?.ifEmpty { null }
            BudgetCatalogItem(
                budgetId = budgetId,
                name =
                    sampleBudgetName(budgetId)?.let { getString(it) }
                        ?: currencyCode?.let { getString(Res.string.session_saved_budget_currency, it) }
                        ?: getString(Res.string.session_saved_budget),
                isEncrypted = budgetId in vaults || budgetId == boundEncryptedBudgetId,
            )
        }
    cachedBudgets = cached
    return cached
}

internal suspend fun TandemMobileSession.hasCachedBudgetSnapshot(budgetId: String): Boolean =
    budgetId.isNotBlank() &&
        budgetId == budgetId.trim() &&
        isCurrentIdentityCacheOwner() &&
        budgetId !in budgetsFromOtherServers() &&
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

/** Sets the signed-in server's local address, saved with its sign-in; null removes it. */
internal suspend fun TandemMobileSession.configureLocalServer(url: String?): Boolean {
    localServerError = null
    val stored = apiClient.exportStoredSession()
    try {
        apiClient.setLocalServerUrl(url)
    } catch (_: TandemApiException) {
        localServerError = uiText(Res.string.session_local_server_invalid)
        isUsingLocalServer = false
        return false
    }
    if (apiClient.exportStoredSession() != stored) persistCurrentSession()
    return refreshLocalServerRoute()
}

/**
 * Re-checks the signed-in server's own local address. An address in the app's settings is never applied here, so one
 * saved for another server never receives this server's sign-in.
 */
internal suspend fun TandemMobileSession.refreshLocalServerRoute(): Boolean {
    val stored = apiClient.exportStoredSession()
    localServerAddress = apiClient.localServerAddress.orEmpty()
    isUsingLocalServer = apiClient.localServerAddress != null && apiClient.refreshLocalServer()
    if (apiClient.exportStoredSession() != stored) persistCurrentSession()
    return isUsingLocalServer
}

private const val CAPABILITIES_REFRESH_MILLIS = 10 * MILLIS_PER_MINUTE
