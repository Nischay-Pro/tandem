@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.data.store.bankSyncFailureAlert
import app.tandemforactual.data.store.forBudget
import app.tandemforactual.data.store.uncategorizedAlert
import app.tandemforactual.data.store.upcomingBillsAlert
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.platformMinuteOfDay
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.hasLoadedBudget
import app.tandemforactual.ui.core.session.syncComplete
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Posts the alerts Tandem can check while it's open: failed bank links, new transactions to categorize and bills coming up. */
@Composable
internal fun LocalAlertEffects(
    postLocalAlert: ((LocalAlert) -> Unit)?,
    state: AppState,
    mobileSession: TandemMobileSession,
    store: AppPreferencesStore?,
) {
    val post by rememberUpdatedState(postLocalAlert)
    val turn = remember { Mutex() }
    val budgetId = state.selectedBudgetId
    val bankLinks = mobileSession.banking.linkedAccountsForBudget(budgetId)
    LaunchedEffect(budgetId, bankLinks, store) {
        if (bankLinks.isEmpty() || store == null) return@LaunchedEffect
        turn.check(post) {
            val failing = bankLinks.filter { it.failure != null }.map { it.name }
            val policy = state.notificationPolicy
            val alert = bankSyncFailureAlert(store, budgetId, failing, policy, platformMinuteOfDay())
            alert?.let { policy.forBudget(it, state.selectedBudgetEncrypted) }
        }
    }
    val synced = mobileSession.showsSyncedCopy(budgetId)
    LaunchedEffect(budgetId, synced, mobileSession.transactionRecords, store) {
        if (!synced || store == null || mobileSession.transactionRecords.isEmpty()) return@LaunchedEffect
        turn.check(post) { newUncategorizedAlert(state, mobileSession, store) }
    }
    val syncedAt = mobileSession.localSyncState?.lastSyncedAtEpochMs
    LaunchedEffect(budgetId, synced, syncedAt, store) {
        if (!synced || store == null) return@LaunchedEffect
        turn.check(post) { dueBillsAlert(state, mobileSession, store) }
    }
}

/**
 * Whether [budgetId] finished a sync this session and everything held in memory is its own. Until then a check would
 * read another budget's storage, or announce what another device already dealt with.
 */
private fun TandemMobileSession.showsSyncedCopy(budgetId: String): Boolean =
    syncComplete(budgetId) && hasLoadedBudget(budgetId) && budgetDisplaySettingsBudgetId == budgetId

/** Runs one check at a time, and through to posting its alert: one cut off in between would count as given without being shown. */
private suspend fun Mutex.check(
    post: ((LocalAlert) -> Unit)?,
    alert: suspend () -> LocalAlert?,
) {
    if (post == null) return
    withLock { withContext(NonCancellable) { alert()?.let(post) } }
}

private suspend fun newUncategorizedAlert(
    state: AppState,
    mobileSession: TandemMobileSession,
    store: AppPreferencesStore,
): LocalAlert? {
    val budgetId = state.selectedBudgetId
    val repository = mobileSession.repository?.takeIf { mobileSession.showsSyncedCopy(budgetId) } ?: return null
    val policy = state.notificationPolicy
    val encrypted = state.selectedBudgetEncrypted
    val settings = mobileSession.budgetDisplaySettings
    val alert =
        uncategorizedAlert(repository, store, budgetId, platformTodayIsoDate(), policy, platformMinuteOfDay()) {
            formatCurrency(it, settings)
        }
    return alert?.let { policy.forBudget(it, encrypted) }
}

private suspend fun dueBillsAlert(
    state: AppState,
    mobileSession: TandemMobileSession,
    store: AppPreferencesStore,
): LocalAlert? {
    val budgetId = state.selectedBudgetId
    val repository = mobileSession.repository?.takeIf { mobileSession.showsSyncedCopy(budgetId) }
    val policy = state.notificationPolicy
    if (repository == null || !policy.allows(AlertKind.UPCOMING_BILLS, platformMinuteOfDay())) return null
    val encrypted = state.selectedBudgetEncrypted
    val settings = mobileSession.budgetDisplaySettings
    val alert = upcomingBillsAlert(repository, store, budgetId, platformTodayIsoDate(), policy) { formatCurrency(it, settings) }
    return alert?.let { policy.forBudget(it, encrypted) }
}
