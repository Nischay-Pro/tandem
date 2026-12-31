package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.openAhead
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.data.store.markSyncFailed
import app.tandemforactual.data.store.stopIfErasedSince
import app.tandemforactual.ui.core.SERVER_SWITCH_RECHECK_MILLIS
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Opens an encrypted [budgetId] before a sync or edit takes the locks other budgets wait for, as its key can be slow to
 * derive. Opening or closing an encrypted budget meanwhile ends the wait. Returns why it couldn't be opened, or null.
 */
internal suspend fun TandemMobileSession.openAhead(
    budgetId: String,
    password: String?,
): Exception? {
    val start = storageChanges.value
    if (password.isNullOrBlank() || !canOpenAhead(budgetId)) return null
    return recoverExpected<Exception?>({
        confirmPerson()
        if (budgetId !in budgetsFromOtherServers() && isCurrentIdentityCacheOwner()) {
            untilStorageChanges(start) { apiClient.openAhead(budgetId, password) }
        }
        null
    }) { it }
}

/**
 * Opens [budgetId], then runs [sync] with the synchronization lock held. Signing out or switching server stops the
 * opening; when that is refused, it starts again. A sync that comes up while a sign-out is under way waits for the
 * answer, as a refused one must lose no send.
 */
internal suspend fun TandemMobileSession.openThenSynchronize(
    budgetId: String,
    password: String?,
    background: Boolean,
    sync: suspend () -> BudgetSyncSummary?,
): BudgetSyncSummary? {
    val storageBefore = storageChanges.value.storage
    val erasuresBefore = budgetErasures.value
    val serverBefore = signedInServer()
    // Whoever holds the lock already can't wait: the sign-out may need it to finish.
    val holdsLock = currentCoroutineContext()[SynchronizationLockHeld]?.lock === synchronizationMutex
    var leaving = storageChanges.value.leaving
    // Null when a sign-out is already under way.
    val leftBefore = leaving.takeUnless { isSigningOut }
    var failure = openAhead(budgetId, password)
    var ran = false
    var summary: BudgetSyncSummary? = null
    while (!ran) {
        while ((isSigningOut && !holdsLock) || storageChanges.value.leaving != leaving) {
            leaving = storageChanges.value.leaving
            while (isSigningOut || isSwitchingServer) delay(SERVER_SWITCH_RECHECK_MILLIS)
            val stayed = storageChanges.value.storage == storageBefore && signedInServer() == serverBefore
            if (stayed) failure = openAhead(budgetId, password)
        }
        // This budget was left while it waited for its key, so there's nothing to sync into.
        if (storageChanges.value.storage != storageBefore) break
        val failed = failure
        withSynchronizationLock {
            // A sign-out that began while this waited for the lock is waited out too, without holding it.
            ran = holdsLock || !isSigningOut
            if (!ran) return@withSynchronizationLock
            if (maySync(serverBefore, leftBefore, erasuresBefore)) {
                summary = synchronizeOpened(budgetId, password, background, failed, erasuresBefore, sync)
            }
        }
    }
    return summary
}

/** Runs [sync], or reports why the budget couldn't be opened for it. */
private suspend fun TandemMobileSession.synchronizeOpened(
    budgetId: String,
    password: String?,
    background: Boolean,
    failure: Exception?,
    erasuresBefore: Int,
    sync: suspend () -> BudgetSyncSummary?,
): BudgetSyncSummary? =
    if (failure != null) {
        failOpening(budgetId, background, failure, erasuresBefore)
    } else {
        if (boundEncryptedBudgetId == budgetId) applySealedInbox(budgetId, password)
        sync()
    }

private fun TandemMobileSession.maySync(
    serverBefore: String?,
    leftBefore: Int?,
    erasuresBefore: Int,
): Boolean {
    // A sign-out erased everything meanwhile. Failing would end the sender that asked, which nothing starts again.
    if (storageChanges.value.leaving != leftBefore && budgetErasures.value != erasuresBefore) return false
    stopIfErasedSince(erasuresBefore)
    // Signed out or on another server by now, which an opening budget doesn't hold up.
    return serverBefore == null || serverBefore == signedInServer()
}

private fun TandemMobileSession.signedInServer(): String? = apiClient.currentServerUrl.takeIf { isAuthenticated }

/** Shows a sync of [budgetId] from before its budget opens, which can take a while, until it ends in any way. */
internal suspend fun <T> TandemMobileSession.shownAsSyncing(
    budgetId: String,
    sync: suspend () -> T,
): T {
    val opening = !syncPresentation.isSyncing || syncPresentation.opening
    presentSync(budgetId, background = false, syncPresentation.begin(budgetId).copy(opening = opening))
    try {
        return sync()
    } finally {
        if (syncPresentation.isSyncing && syncPresentation.budgetId == budgetId) syncPresentation = syncPresentation.stopped()
    }
}

internal fun TandemMobileSession.canOpenAhead(budgetId: String): Boolean {
    val signedIn = isAuthenticated && !isSigningOut
    return signedIn && !isDemoBudgetId(budgetId) && !encryptedStorageMissing(budgetId)
}

/** Reports a sync of [budgetId] whose budget couldn't be opened, and records it with the budget as a failed sync does. */
internal suspend fun TandemMobileSession.failOpening(
    budgetId: String,
    background: Boolean,
    error: Exception,
    erasuresBefore: Int,
): BudgetSyncSummary? {
    val code = (error as? TandemApiException)?.errorCode ?: SYNC_REQUEST_FAILED_ERROR_CODE
    val opened = storage?.takeIf { it.budgetId == null || it.budgetId == budgetId }
    expectedResult { opened?.repository?.markSyncFailed(budgetId, code, erasuresBefore) }
    return failSync(budgetId, background, error)
}

/** Reports a sync of [budgetId] that ended with [error]; there's no summary to return. */
internal fun TandemMobileSession.failSync(
    budgetId: String,
    background: Boolean,
    error: Exception,
): BudgetSyncSummary? {
    replacedBudgets.reportSyncFailure(budgetId, error)
    if (!isObservedBudget(budgetId)) hiddenSyncFailures += budgetId
    // A background failure stays quiet unless it brings an older error up to date.
    reportSyncFailure(budgetId, quiet = background && syncPresentation.error == null, error)
    return null
}

/**
 * Ends the wait for a budget that is still opening, its first download included, as that holds the budget lock. Its sync
 * goes on by itself when leaving the server [mayBeRefused] and is.
 */
internal fun TandemMobileSession.stopOpening(mayBeRefused: Boolean) {
    // Signing out or switching server leaves the budget the question is about.
    earlierCopies.question = null
    storageChanges.update { if (mayBeRefused) it.copy(leaving = it.leaving + 1) else it.copy(storage = it.storage + 1) }
}

private suspend fun TandemMobileSession.untilStorageChanges(
    start: StorageChanges,
    work: suspend () -> Unit,
) {
    coroutineScope {
        val working = launch { work() }
        val watching =
            launch {
                storageChanges.first { it != start }
                working.cancel()
            }
        working.join()
        watching.cancel()
    }
}
