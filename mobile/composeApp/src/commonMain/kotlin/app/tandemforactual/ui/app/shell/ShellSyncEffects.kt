@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.core.session.NetworkKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.session.loadBudgets
import app.tandemforactual.ui.core.session.refreshLocalServerRoute
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.canSendUnsentWork
import app.tandemforactual.ui.core.state.shouldTriggerAutomaticSync
import app.tandemforactual.ui.core.state.shouldTriggerAutomaticSyncForRouteEntry
import app.tandemforactual.ui.core.state.unsentWorkRetryDelayMillis
import app.tandemforactual.ui.feature.sync.syncCenterWork
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Points the session at the local server and retries queued work and sync on resume and reconnect; returns the automatic sync request. */
@Composable
internal fun rememberAutomaticSync(ctx: ShellContext): State<() -> Unit> {
    val env = ctx.env
    val state = ctx.state
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    val currentNetworkKind by env.currentNetwork.collectAsState()
    LaunchedEffect(mobileSession.authenticatedDevice?.deviceId, currentNetworkKind) {
        mobileSession.refreshLocalServerRoute()
        if (currentNetworkKind != null && mobileSession.budgetError != null && mobileSession.isAuthenticated) {
            mobileSession.loadBudgets()
        }
    }
    LaunchedEffect(mobileSession.localServerAddress, shell.sessionRestoreComplete, state.settingsStorageReady) {
        if (shell.sessionRestoreComplete && state.settingsStorageReady) state.localServerUrl = mobileSession.localServerAddress
    }
    val automaticSyncRequest = rememberUpdatedState(newValue = { requestAutomaticSync(ctx, currentNetworkKind) })
    LaunchedEffect(env.appResumeEvents) {
        env.appResumeEvents.collect {
            mobileSession.budgetQueue.retryQueuedBudgetReorders()
            mobileSession.schedules.retryQueuedScheduleActions()
            automaticSyncRequest.value()
        }
    }
    LaunchedEffect(env.networkRestoredEvents) {
        env.networkRestoredEvents.collect {
            mobileSession.budgetQueue.retryQueuedBudgetReorders()
            mobileSession.schedules.retryQueuedScheduleActions()
            if (shell.lastAutomaticSyncBudgetId == state.selectedBudgetId) shell.lastAutomaticSyncAtEpochMillis = null
            automaticSyncRequest.value()
        }
    }
    LaunchedEffect(mobileSession.isSyncing, shell.pendingAutomaticSync) {
        if (!mobileSession.isSyncing && shell.pendingAutomaticSync) {
            shell.pendingAutomaticSync = false
            automaticSyncRequest.value()
        }
    }
    return automaticSyncRequest
}

private fun requestAutomaticSync(
    ctx: ShellContext,
    currentNetworkKind: NetworkKind?,
) {
    val state = ctx.state
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    val now = ctx.env.nowEpochMillis()
    if (!state.syncNetwork.allows(currentNetworkKind)) return
    if (mobileSession.isSyncing || shell.automaticSyncInFlight) {
        shell.pendingAutomaticSync = true
    } else if (
        shouldTriggerAutomaticSync(
            isBudgetVisible = ctx.route == AppRoute.BUDGET,
            isAuthenticated = mobileSession.isAuthenticated,
            syncOnOpen = state.syncOnOpen,
            budgetId = state.selectedBudgetId,
            isSyncing = false,
            encryptedBudgetNeedsPassword = state.selectedBudgetEncrypted,
            hasEncryptionPassword = state.encryptedPassword.isNotBlank(),
            lastAutomaticSyncAtEpochMillis =
                shell.lastAutomaticSyncAtEpochMillis.takeIf {
                    shell.lastAutomaticSyncBudgetId == state.selectedBudgetId
                },
            nowEpochMillis = now,
        )
    ) {
        val budgetId = state.selectedBudgetId
        val encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() }
        shell.automaticSyncInFlight = true
        shell.lastAutomaticSyncAtEpochMillis = now
        shell.lastAutomaticSyncBudgetId = budgetId
        ctx.coroutineScope.launch {
            try {
                mobileSession.synchronize(budgetId, encryptionPassword)
            } finally {
                shell.automaticSyncInFlight = false
            }
        }
    }
}

/**
 * Keeps trying to send changes saved on this device while any are left, on every screen, waiting longer after each try.
 * Coming back to the app or getting a connection back starts over with a short wait.
 */
@Composable
internal fun UnsentWorkRetryEffect(
    ctx: ShellContext,
    isAppInForeground: Boolean,
) {
    var reconnects by remember { mutableIntStateOf(0) }
    LaunchedEffect(ctx.env.networkRestoredEvents) { ctx.env.networkRestoredEvents.collect { reconnects += 1 } }
    LaunchedEffect(isAppInForeground, reconnects) {
        if (!isAppInForeground) return@LaunchedEffect
        snapshotFlow { unsentWorkReady(ctx.state, ctx.mobileSession) }.collectLatest { ready -> if (ready) retryUnsentWork(ctx) }
    }
}

private fun unsentWorkReady(
    state: AppState,
    mobileSession: TandemMobileSession,
): Boolean =
    canSendUnsentWork(
        isAuthenticated = mobileSession.isAuthenticated,
        budgetId = state.selectedBudgetId,
        readOnly = state.readOnlyMode,
        encryptedBudgetNeedsPassword = state.selectedBudgetEncrypted,
        hasEncryptionPassword = state.encryptedPassword.isNotBlank(),
    ) &&
        syncCenterWork(state, mobileSession).hasUnsentWork

private suspend fun retryUnsentWork(ctx: ShellContext) {
    var attempt = 0
    while (true) {
        delay(unsentWorkRetryDelayMillis(attempt))
        attempt += 1
        snapshotFlow { ctx.mobileSession.isSyncing }.first { !it }
        if (ctx.state.syncNetwork.allows(ctx.env.currentNetwork.value)) {
            val budgetId = ctx.state.selectedBudgetId
            val password = ctx.state.encryptedPassword.takeIf { it.isNotBlank() }
            // One try per wait for what is queued, whether or not the sync goes through.
            ctx.mobileSession.budgetQueue.retryQueuedBudgetReorders()
            ctx.coroutineScope.launch { ctx.mobileSession.synchronize(budgetId, password, background = true) }.join()
        }
    }
}

/** Requests an automatic sync when a route that should refresh the budget comes into view. */
@Composable
internal fun RouteSyncEffect(
    ctx: ShellContext,
    automaticSyncRequest: State<() -> Unit>,
) {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    val route = ctx.route
    LaunchedEffect(
        route,
        state.selectedBudgetId,
        state.syncOnOpen,
        mobileSession.isAuthenticated,
        state.selectedBudgetEncrypted,
        state.encryptedPassword,
    ) {
        if (shouldTriggerAutomaticSyncForRouteEntry(ctx.shell.previousRoute, route) && canSyncSelectedBudgetOnOpen(state, mobileSession)) {
            automaticSyncRequest.value()
        }
        ctx.shell.previousRoute = route
    }
}

internal fun canSyncSelectedBudgetOnOpen(
    state: AppState,
    mobileSession: TandemMobileSession,
): Boolean =
    state.syncOnOpen &&
        mobileSession.isAuthenticated &&
        state.selectedBudgetId.isNotBlank() &&
        (!state.selectedBudgetEncrypted || state.encryptedPassword.isNotBlank())
