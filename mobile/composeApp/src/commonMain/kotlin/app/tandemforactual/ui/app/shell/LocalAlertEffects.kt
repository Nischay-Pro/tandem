@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.bankSyncFailureAlert
import app.tandemforactual.data.store.forBudget
import app.tandemforactual.data.store.uncategorizedAlert
import app.tandemforactual.data.store.upcomingBillsAlert
import app.tandemforactual.ui.core.format.platformMinuteOfDay
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency

/** Posts the alerts Tandem can check while it's open: failed bank links, new transactions to categorize and bills coming up. */
@Composable
internal fun LocalAlertEffects(
    env: ShellEnvironment,
    state: AppState,
    mobileSession: TandemMobileSession,
    appPreferencesStore: AppPreferencesStore?,
) {
    val bankLinks = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId)
    LaunchedEffect(state.selectedBudgetId, bankLinks) {
        val links = bankLinks.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        val store = appPreferencesStore ?: return@LaunchedEffect
        val post = env.postLocalAlert ?: return@LaunchedEffect
        val failing = links.filter { it.failure != null }.map { it.name }
        val policy = state.notificationPolicy
        bankSyncFailureAlert(store, state.selectedBudgetId, failing, policy, platformMinuteOfDay())?.let {
            post(policy.forBudget(it, state.selectedBudgetEncrypted))
        }
    }
    LaunchedEffect(mobileSession.transactionRecords) {
        val repository = mobileSession.repository ?: return@LaunchedEffect
        val store = appPreferencesStore ?: return@LaunchedEffect
        val post = env.postLocalAlert ?: return@LaunchedEffect
        if (state.selectedBudgetId.isBlank() || mobileSession.transactionRecords.isEmpty()) return@LaunchedEffect
        val policy = state.notificationPolicy
        uncategorizedAlert(repository, store, state.selectedBudgetId, platformTodayIsoDate(), policy, platformMinuteOfDay()) {
            state.formatCurrency(it)
        }?.let { post(policy.forBudget(it, state.selectedBudgetEncrypted)) }
    }
    UpcomingBillsAlertEffect(env, state, mobileSession, appPreferencesStore)
}

/** Announces bills coming up after a sync with Tandem open, so they don't wait for background sync. */
@Composable
private fun UpcomingBillsAlertEffect(
    env: ShellEnvironment,
    state: AppState,
    mobileSession: TandemMobileSession,
    appPreferencesStore: AppPreferencesStore?,
) {
    val syncedAt = mobileSession.localSyncState?.lastSyncedAtEpochMs
    LaunchedEffect(state.selectedBudgetId, syncedAt, mobileSession.scheduleRecords) {
        val repository = mobileSession.repository ?: return@LaunchedEffect
        val store = appPreferencesStore ?: return@LaunchedEffect
        val post = env.postLocalAlert ?: return@LaunchedEffect
        val policy = state.notificationPolicy
        val ready = syncedAt != null && mobileSession.scheduleRecords.isNotEmpty()
        if (!ready || !policy.allows(AlertKind.UPCOMING_BILLS, platformMinuteOfDay())) return@LaunchedEffect
        upcomingBillsAlert(repository, store, state.selectedBudgetId, platformTodayIsoDate(), policy) { state.formatCurrency(it) }
            ?.let { post(policy.forBudget(it, state.selectedBudgetEncrypted)) }
    }
}
