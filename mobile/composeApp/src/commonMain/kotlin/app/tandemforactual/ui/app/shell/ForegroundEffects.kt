@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.automation.AutomationBudgets
import app.tandemforactual.ui.core.platform.runDueAutomaticBackup
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.hasLoadedBudget
import app.tandemforactual.ui.core.session.refreshServerCapabilities
import app.tandemforactual.ui.core.session.refreshServerVersions
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Refreshes server capabilities and budget flags, and times the interface mode and budget switch covers. */
@Composable
internal fun ForegroundEffects(
    ctx: ShellContext,
    isAppInForeground: Boolean,
) {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    LaunchedEffect(mobileSession.authenticatedDevice?.deviceId, isAppInForeground) {
        if (mobileSession.authenticatedDevice != null && isAppInForeground) mobileSession.refreshServerCapabilities(force = true)
    }
    LaunchedEffect(mobileSession.authenticatedDevice?.deviceId, isAppInForeground) {
        if (mobileSession.authenticatedDevice != null && isAppInForeground) mobileSession.refreshServerVersions()
    }
    val backup = state.automaticBackup
    LaunchedEffect(isAppInForeground, state.settingsStorageReady, backup.enabled, backup.intervalHours, backup.destination) {
        if (!isAppInForeground || !state.settingsStorageReady) return@LaunchedEffect
        delay(BACKUP_SETTINGS_SAVED_MS)
        expectedResult { runDueAutomaticBackup() }
        mobileSession.preferencesStore?.let { store -> runCatching { store.read() }.onSuccess(state::restoreAutomaticBackupStatus) }
    }
    LaunchedEffect(mobileSession.budgets, mobileSession.budgetCatalogLoaded) {
        if (mobileSession.budgetCatalogLoaded) state.automationBudgets = AutomationBudgets.encode(mobileSession.budgets)
    }
    LaunchedEffect(mobileSession.budgets, state.selectedBudgetId) {
        mobileSession.budgets.firstOrNull { it.budgetId == state.selectedBudgetId }?.let {
            if (state.selectedBudgetEncrypted != it.isEncrypted) state.selectedBudgetEncrypted = it.isEncrypted
        }
    }
    LaunchedEffect(state.modeSwitchTarget) {
        val target = state.modeSwitchTarget ?: return@LaunchedEffect
        delay(MODE_SWITCH_COVER_MS)
        state.interfaceMode = target
        delay(BUDGET_SWITCH_SPLASH_MIN_MS)
        state.modeSwitchTarget = null
    }
    LaunchedEffect(state.budgetSwitchSplashId) {
        val budgetId = state.budgetSwitchSplashId ?: return@LaunchedEffect
        val shown = TimeSource.Monotonic.markNow()
        withTimeoutOrNull(BUDGET_SWITCH_SPLASH_MAX_MS) { snapshotFlow { mobileSession.hasLoadedBudget(budgetId) }.first { it } }
        delay(BUDGET_SWITCH_SETTLE_MS)
        delay((BUDGET_SWITCH_SPLASH_MIN_MS - shown.elapsedNow().inWholeMilliseconds).coerceAtLeast(0))
        if (state.budgetSwitchSplashId == budgetId) state.budgetSwitchSplashId = null
    }
}

/** Pulls remote changes while the budget is open. */
@Composable
internal fun PeriodicSyncEffects(
    ctx: ShellContext,
    isAppInForeground: Boolean,
) {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    LaunchedEffect(
        isAppInForeground,
        state.syncOnOpen,
        mobileSession.isAuthenticated,
        state.selectedBudgetId,
        state.selectedBudgetEncrypted,
        state.encryptedPassword,
    ) {
        if (!isAppInForeground || !canSyncSelectedBudgetOnOpen(state, mobileSession)) {
            return@LaunchedEffect
        }
        // Pick up changes from Actual and other devices while the budget is open.
        while (true) {
            delay(BUDGET_PERIODIC_SYNC_INTERVAL_MS)
            if (!mobileSession.isSyncing &&
                !mobileSession.isPerformingBudgetAction &&
                state.syncNetwork.allows(ctx.env.currentNetwork.value)
            ) {
                val password = state.encryptedPassword.takeIf { it.isNotBlank() }
                mobileSession.synchronize(state.selectedBudgetId, password, background = true)
                if (!state.readOnlyMode) runCatching { mobileSession.banking.runAutomaticBankSyncIfDue(state.selectedBudgetId, password) }
            }
        }
    }
}

private const val BUDGET_SWITCH_SPLASH_MIN_MS = 700L
private const val BUDGET_SWITCH_SPLASH_MAX_MS = 5 * MILLIS_PER_SECOND
private const val BUDGET_SWITCH_SETTLE_MS = 250L
private const val BACKUP_SETTINGS_SAVED_MS = 2 * MILLIS_PER_SECOND
private const val MODE_SWITCH_COVER_MS = 220L

/** How often an open budget pulls changes from the server while the app is on screen. */
private const val BUDGET_PERIODIC_SYNC_INTERVAL_MS = MILLIS_PER_MINUTE
