@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.app.screenRegistry
import app.tandemforactual.ui.core.session.forgetDevice
import app.tandemforactual.ui.core.session.forgetDeviceLocally
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The screen registered for [visibleEntry], wired to the shell's live data and actions. The context keeps its identity
 * until the data it carries changes, so a shell recomposition such as a route change skips the screen.
 */
@Composable
internal fun ShellScreen(
    ctx: ShellContext,
    visibleEntry: AppRouteEntry,
) {
    val latest = rememberUpdatedState(ctx)
    val shell = ctx.shell
    val foreground = remember(shell, visibleEntry) { derivedStateOf { shell.backStack.lastOrNull() == visibleEntry } }
    val navigation = remember(latest) { latestNavigation { latest.value.navigation } }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val context =
        remember(
            visibleEntry.route,
            ctx.state,
            ctx.mobileSession,
            ctx.env,
            shell,
            foreground,
            navigation,
            scope,
            uriHandler,
            shell.merchantIconMatcher,
            shell.merchantIconMatcherLoadError,
            shell.merchantIconCatalog,
            shell.merchantIconCatalogLoadError,
            shell.liveTransactions,
            shell.liveActivityTransactions,
            shell.activityWindowTransactions,
            shell.liveUncategorized,
            shell.liveAccounts,
            shell.liveSchedules,
            shell.liveBudgetMonth,
            shell.currentBudgetMonth,
        ) {
            shellScreenContext(latest, visibleEntry.route, foreground, navigation, scope, uriHandler)
        }
    screenRegistry.getValue(visibleEntry.route)(context)
}

private fun shellScreenContext(
    latest: State<ShellContext>,
    route: AppRoute,
    foreground: State<Boolean>,
    navigation: AppNavigation,
    scope: CoroutineScope,
    uriHandler: UriHandler,
): ScreenContext {
    val ctx = latest.value
    val env = ctx.env
    val shell = ctx.shell
    return ScreenContext(
        route = route,
        foreground = { foreground.value },
        state = ctx.state,
        deviceName = env.deviceName,
        navigation = navigation,
        mobileSession = ctx.mobileSession,
        reportsDataCache = shell.reportsDataCache,
        onSignIn = { latest.value.signInActions.signIn() },
        onStartOpenIdSignIn = { latest.value.signInActions.startOpenIdSignIn() },
        onRefreshBudgets = { latest.value.signInActions.refreshBudgets() },
        onPrepareBudgetUnlock = { latest.value.signInActions.prepareBudgetUnlock(it) },
        onOpenSelectedBudget = { latest.value.signInActions.openSelectedBudget(it) },
        onAppLockOn = {
            latest.value.shell.appLockState
                .unlock()
        },
        onRetrySync = { latest.value.shell.syncRetryCounter += 1 },
        backgroundSyncSupported = env.onBackgroundSyncSettingsChanged != null,
        merchantIconMatcher = shell.merchantIconMatcher,
        merchantIconMatcherLoadError = shell.merchantIconMatcherLoadError,
        merchantIconCatalog = shell.merchantIconCatalog,
        merchantIconCatalogLoadError = shell.merchantIconCatalogLoadError,
        liveTransactions = shell.liveTransactions,
        liveActivityTransactions = shell.liveActivityTransactions,
        activityWindowTransactions = shell.activityWindowTransactions,
        liveUncategorized = shell.liveUncategorized,
        onActivitySelectionTotalChanged = { latest.value.budgetScoped.activitySelectionTotalMinor = it },
        liveAccounts = shell.liveAccounts,
        liveSchedules = shell.liveSchedules,
        liveBudgetMonth = shell.liveBudgetMonth,
        currentBudgetMonth = shell.currentBudgetMonth,
        onSyncNow = { latest.value.budgetActions.syncNow() },
        onBudgetGroupReorderModeChange = { latest.value.budgetScoped.budgetGroupReorderActive = it },
        onSaveTransaction = { date, done -> latest.value.budgetActions.saveTransaction(date, done) },
        onDeleteTransaction = { latest.value.budgetActions.deleteTransaction(it) },
        onCreateTransaction = { date, addAnother -> latest.value.budgetActions.createTransaction(date, addAnother) },
        onResolveConflict = { id, keep, revision -> latest.value.pendingWriteActions.resolveConflict(id, keep, revision) },
        onDiscardWrite = { latest.value.pendingWriteActions.discardWrite(it) },
        onRetryUncertainWrite = { latest.value.pendingWriteActions.retryUncertainWrite(it) },
        onCheckUncertainWriteStatus = { latest.value.pendingWriteActions.checkUncertainWriteStatus(it) },
        onForgetDevice = { latest.value.run { coroutineScope.launch { mobileSession.forgetDevice() } } },
        onForgetDeviceLocally = { latest.value.run { coroutineScope.launch { mobileSession.forgetDeviceLocally() } } },
        onRequestNotificationPermission = env.onRequestNotificationPermission,
        onOpenNotificationSettings = env.onOpenNotificationSettings,
        notificationPermissionEnabled = env.notificationPermissionEnabled,
        onToggleNotificationPermission = env.onToggleNotificationPermission,
        scope = scope,
        uriHandler = uriHandler,
    )
}
