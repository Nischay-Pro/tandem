package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.budgetsWithUnresolvedWrites
import app.tandemforactual.data.store.clearAllLocalData
import app.tandemforactual.data.store.forgetBudgetServers
import app.tandemforactual.data.store.sameActualServer
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_in_erase_unfinished
import app.tandemforactual.ui.generated.resources.session_sign_in_pending_check_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_pending_other_account
import app.tandemforactual.ui.generated.resources.session_sign_in_verify_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.StringResource

/**
 * Saves local cache ownership before any sync can expose another account's records. False when it couldn't, or when
 * [TandemMobileSession.signInQuestion] has to be answered first; [approved] budgets may lose the plans kept only here.
 */
internal suspend fun TandemMobileSession.acceptAuthenticatedIdentity(
    device: AuthenticatedDevice,
    previousSession: String?,
    approved: Set<String> = emptySet(),
): Boolean {
    signInQuestion = null
    ownerMutex.withLock { authenticatedDevice = device }
    val store = preferencesStore
    val refusal = store?.let { claimBudgetCache(it, device, previousSession, approved) }
    if (refusal != null) {
        refuseSignIn(refusal, previousSession)
    } else {
        connectedServerHeaders = apiClient.customHeaders
        if (store != null) clearSignInFailures()
        dropSavedServer(apiClient.currentServerUrl)
    }
    return refusal == null
}

private sealed interface ClaimRefusal {
    class Blocked(
        val message: StringResource,
    ) : ClaimRefusal

    class NeedsAnswer(
        val atRisk: PlansAtRisk,
    ) : ClaimRefusal
}

private suspend fun TandemMobileSession.refuseSignIn(
    refusal: ClaimRefusal,
    previousSession: String?,
) {
    val refused = apiClient.exportStoredSession()
    restorePreviousSessionAfterSignIn(previousSession)
    if (!previousSession.isNullOrBlank()) refreshLocalServerRoute()
    when (refusal) {
        is ClaimRefusal.Blocked -> signInError = uiText(refusal.message)
        is ClaimRefusal.NeedsAnswer -> signInQuestion = refused?.let { SignInQuestion(refusal.atRisk, it) }
    }
}

private suspend fun TandemMobileSession.claimBudgetCache(
    store: AppPreferencesStore,
    device: AuthenticatedDevice,
    previousSession: String?,
    approved: Set<String>,
): ClaimRefusal? {
    val serverUrl = apiClient.currentServerUrl
    if (serverUrl.isNullOrBlank() || !apiClient.isAuthenticated) {
        return ClaimRefusal.Blocked(Res.string.session_sign_in_verify_failed)
    }
    if (!finishPendingErase()) return ClaimRefusal.Blocked(Res.string.session_sign_in_erase_unfinished)
    if (!budgetQueue.restoreBudgetReorderQueue()) return ClaimRefusal.Blocked(Res.string.session_sign_in_pending_check_failed)
    val owner = serverIdentity(serverUrl, device.principalId)
    val erase = budgetsToErase(store, owner)
    val lost =
        lostChanges(store, erase, previousSession, approved)
            ?: return ClaimRefusal.Blocked(Res.string.session_sign_in_pending_other_account)
    plansAtRisk(store, erase, owner, serverUrl, approved, lost)?.let { return ClaimRefusal.NeedsAnswer(it) }
    removeSampleBudgets()
    eraseBudgets(store, erase)
    val previous = ownerMutex.withLock { store.activeServer().also { store.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, owner) } }
    if (previous != null && previous != owner) closeBudgetsOfPreviousOwner()
    return null
}

/** Closes what the last person had open, an unlocked encrypted budget included, here and in widgets, watch and notifications. */
internal suspend fun TandemMobileSession.closeBudgetsOfPreviousOwner() {
    unbindEncryptedBudgetDatabase()
    forgetEncryptionPasswords()
    replacedBudgets.forget()
    transactions.undoNotices.forEach { transactions.dismissUndoNotice(it.id) }
    clearCachedBudgetPresentation()
    onOwnerChanged()
}

/**
 * Budgets from a server that is neither [owner]'s nor saved, as signing in to another server always erased. Another
 * person's budgets on a kept server stay, hidden until they sign in again. None while the saved servers can't be read.
 * [lostChanges] says whether they may go yet.
 */
internal suspend fun TandemMobileSession.budgetsToErase(
    store: AppPreferencesStore,
    owner: String,
): Set<String> {
    val previous = store.activeServer()
    previous?.let { claimLocalBudgets(it) }
    if (!savedServersReadable) return emptySet()
    val kept = savedServers.mapTo(mutableSetOf()) { it.owner } + owner
    val servers = budgetServerMap()
    return (localBudgetIdsOnDevice() + servers.keys).filterTo(mutableSetOf()) { budgetId ->
        val server = servers[budgetId] ?: previous
        server == null || kept.none { sameActualServer(it, server) }
    }
}

/** Erases [erase] here, encrypted copies included. */
internal suspend fun TandemMobileSession.eraseBudgets(
    store: AppPreferencesStore,
    erase: Set<String>,
) {
    if (erase.isEmpty()) return
    if (savedServers.isEmpty() && erase.containsAll(localBudgetIdsOnDevice())) {
        budgetQueue.budgetQueuePersistenceMutex.withLock {
            budgetQueue.budgetReorderQueueState = BudgetReorderQueueState()
            budgetQueue.budgetQueueLoaded = true
            listOfNotNull(mainStorage?.repository, repository).distinct().forEach { it.clearAllLocalData() }
            store.putValue(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "")
        }
    }
    erase.forEach { eraseBudgetFromDevice(it, budgetVault) }
    store.forgetBudgetServers(erase)
    clearCachedBudgetPresentation()
}

/** The budgets among [budgetIds] with changes their server lacks, waiting to be sent or already applied to their copy here. */
internal suspend fun TandemMobileSession.budgetsWithUnsentChanges(
    budgetIds: Set<String>,
    lockedEntries: Boolean = true,
): Set<String> {
    val waiting =
        budgetQueue.budgetReorderQueue.moves.map { it.budgetId } +
            listOfNotNull(mainStorage?.repository, repository).flatMap { it.budgetsWithUnresolvedWrites() } +
            vaultsWithUnsentEdits()
    val sealable = if (lockedEntries) budgetIds else budgetIds intersect setOfNotNull(boundEncryptedBudgetId)
    return (budgetIds intersect waiting.toSet()) + changedCopies(budgetIds).waiting + budgetsWithSealedEntries(sealable)
}

internal suspend fun TandemMobileSession.hasUnsentChanges(
    budgetIds: Set<String>,
    lockedEntries: Boolean = true,
): Boolean = budgetsWithUnsentChanges(budgetIds, lockedEntries).isNotEmpty()

/** A sign-in that worked answers every earlier "sign in again", so those go until a sync says otherwise. */
internal fun TandemMobileSession.clearSignInFailures() {
    if (syncRecovery == SyncRecovery.SIGN_IN) syncPresentation = syncPresentation.copy(error = null, errorCode = null, errorStatus = null)
    credentialStorageError = null
    planning.signedInAgain()
}

internal suspend fun TandemMobileSession.restorePreviousSessionAfterSignIn(previousSession: String?) {
    if (previousSession.isNullOrBlank()) {
        apiClient.forgetSession()
        authenticatedDevice = null
        return
    }
    try {
        authenticatedDevice = apiClient.restoreStoredSession(previousSession)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        apiClient.forgetSession()
        authenticatedDevice = null
    }
}
