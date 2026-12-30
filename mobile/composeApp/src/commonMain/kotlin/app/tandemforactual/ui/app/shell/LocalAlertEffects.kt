@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.isYearReviewOff
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.data.store.NotificationPolicy
import app.tandemforactual.data.store.bankSyncFailureAlert
import app.tandemforactual.data.store.checkUncategorized
import app.tandemforactual.data.store.checkUpcomingBills
import app.tandemforactual.data.store.forBudget
import app.tandemforactual.data.store.yearReviewReminderAlert
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.platformMinuteOfDay
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.hasLoadedBudget
import app.tandemforactual.ui.core.session.mayShowBudget
import app.tandemforactual.ui.core.session.syncComplete
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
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
    appResumeEvents: Flow<Unit> = emptyFlow(),
    notificationPermissionEnabled: Boolean? = null,
    today: () -> String = ::platformTodayIsoDate,
) {
    val post by rememberUpdatedState(postLocalAlert)
    val turn = remember { Mutex() }
    val budgetId = state.selectedBudgetId
    val bankLinks = mobileSession.banking.linkedAccountsForBudget(budgetId)
    LaunchedEffect(budgetId, bankLinks, store) {
        if (bankLinks.isEmpty() || store == null) return@LaunchedEffect
        turn.ifShown(mobileSession, budgetId) {
            val failing = bankLinks.filter { it.failure != null }.map { it.name }
            val policy = state.notificationPolicy
            announce(post, policy, state.selectedBudgetEncrypted) {
                bankSyncFailureAlert(store, budgetId, failing, policy, platformMinuteOfDay())
            }
        }
    }
    val synced = mobileSession.showsSyncedCopy(budgetId)
    LaunchedEffect(budgetId, synced, mobileSession.transactionRecords, store) {
        if (!synced || store == null || mobileSession.transactionRecords.isEmpty()) return@LaunchedEffect
        turn.ifShown(mobileSession, budgetId) { announceUncategorized(post, state, mobileSession, store) }
    }
    val syncedAt = mobileSession.localSyncState?.lastSyncedAtEpochMs
    LaunchedEffect(budgetId, synced, syncedAt, store) {
        if (!synced || store == null) return@LaunchedEffect
        turn.ifShown(mobileSession, budgetId) { announceBills(post, state, mobileSession, store) }
    }
    YearReviewReminderEffect(post, state, mobileSession, store, turn, appResumeEvents, notificationPermissionEnabled, today)
}

@Composable
private fun YearReviewReminderEffect(
    post: ((LocalAlert) -> Unit)?,
    state: AppState,
    mobileSession: TandemMobileSession,
    store: AppPreferencesStore?,
    turn: Mutex,
    appResumeEvents: Flow<Unit>,
    notificationPermissionEnabled: Boolean?,
    currentDate: () -> String,
) {
    val budgetId = state.selectedBudgetId
    val policy = state.notificationPolicy
    val settingsReady = state.settingsStorageReady
    val encrypted = state.selectedBudgetEncrypted
    val syncs = mobileSession.planning.syncsRecorded
    LaunchedEffect(budgetId, policy, store, appResumeEvents, settingsReady, notificationPermissionEnabled, syncs) {
        suspend fun checkAnnualReview() {
            val today = currentDate()
            if (!settingsReady) return
            if (!today.isDecemberDate()) return
            if (store == null) return
            if (notificationPermissionEnabled == false) return
            if (!policy.allows(AlertKind.YEAR_REVIEW, platformMinuteOfDay())) return
            turn.ifShown(mobileSession, budgetId) {
                announce(post, policy, encrypted) { mobileSession.yearReviewReminder(store, budgetId, today) }
            }
        }
        checkAnnualReview()
        appResumeEvents.collect {
            checkAnnualReview()
        }
    }
}

/**
 * The December reminder, unless this budget's Year in review is turned off. It waits for the first planning sync, which
 * can bring that choice from another device.
 */
internal suspend fun TandemMobileSession.yearReviewReminder(
    store: AppPreferencesStore,
    budgetId: String,
    today: String,
): LocalAlert? {
    if (!planning.firstSyncDone(budgetId) || planning.planningStore(budgetId)?.isYearReviewOff() == true) return null
    return yearReviewReminderAlert(store, budgetId, today)
}

private fun String.isDecemberDate(): Boolean = substringAfter('-', "").startsWith("12-")

/** Clears the tray of alerts about a budget once another one (or none) is open, so a tap can't land in the wrong budget. */
@Composable
internal fun CancelAlertsOnBudgetSwitch(
    budgetId: String,
    onBudgetClosed: (() -> Unit)?,
) {
    val closed by rememberUpdatedState(onBudgetClosed)
    var shown by remember { mutableStateOf(budgetId) }
    LaunchedEffect(budgetId) {
        if (shown.isNotBlank() && shown != budgetId) closed?.invoke()
        shown = budgetId
    }
}

/**
 * Whether [budgetId] finished a sync this session and everything held in memory is its own. Until then a check would
 * read another budget's storage, or announce what another device already dealt with.
 */
private fun TandemMobileSession.showsSyncedCopy(budgetId: String): Boolean =
    syncComplete(budgetId) && hasLoadedBudget(budgetId) && budgetDisplaySettingsBudgetId == budgetId

/** Runs one [check] at a time, and only on a budget kept for whoever is signed in now. */
private suspend fun Mutex.ifShown(
    mobileSession: TandemMobileSession,
    budgetId: String,
    check: suspend () -> Unit,
) = withLock { if (mobileSession.mayShowBudget(budgetId)) check() }

/**
 * Saves what [record] announces and shows it, without stopping in between: cut off there, an alert would count as given
 * without being shown. The reads before it can stop, such as when locking closes the budget they read.
 */
private suspend fun announce(
    post: ((LocalAlert) -> Unit)?,
    policy: NotificationPolicy,
    encrypted: Boolean,
    record: suspend () -> LocalAlert?,
) {
    if (post == null) return
    withContext(NonCancellable) { record()?.let { post(policy.forBudget(it, encrypted)) } }
}

private suspend fun announceUncategorized(
    post: ((LocalAlert) -> Unit)?,
    state: AppState,
    mobileSession: TandemMobileSession,
    store: AppPreferencesStore,
) {
    val budgetId = state.selectedBudgetId
    val repository = mobileSession.repository?.takeIf { mobileSession.showsSyncedCopy(budgetId) } ?: return
    val policy = state.notificationPolicy
    val encrypted = state.selectedBudgetEncrypted
    val settings = mobileSession.budgetDisplaySettings
    val checked =
        checkUncategorized(repository, store, budgetId, platformTodayIsoDate(), policy, platformMinuteOfDay()) {
            formatCurrency(it, settings)
        }
    announce(post, policy, encrypted) { checked.record(store) }
}

private suspend fun announceBills(
    post: ((LocalAlert) -> Unit)?,
    state: AppState,
    mobileSession: TandemMobileSession,
    store: AppPreferencesStore,
) {
    val budgetId = state.selectedBudgetId
    val repository = mobileSession.repository?.takeIf { mobileSession.showsSyncedCopy(budgetId) }
    val policy = state.notificationPolicy
    if (repository == null || !policy.allows(AlertKind.UPCOMING_BILLS, platformMinuteOfDay())) return
    val encrypted = state.selectedBudgetEncrypted
    val settings = mobileSession.budgetDisplaySettings
    val checked = checkUpcomingBills(repository, store, budgetId, platformTodayIsoDate(), policy) { formatCurrency(it, settings) }
    announce(post, policy, encrypted) { checked.record(store) }
}
