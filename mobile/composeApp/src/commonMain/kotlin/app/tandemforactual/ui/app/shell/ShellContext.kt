package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.platform.UriHandler
import app.tandemforactual.ui.app.isFullScreen
import app.tandemforactual.ui.app.isTransactionForm
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.hasBudget
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.feature.auth.appContentLocked
import app.tandemforactual.ui.feature.auth.holdsServerOrBudget

/** Everything one composition of the app shell shares, rebuilt on every composition. */
internal class ShellContext(
    val env: ShellEnvironment,
    val state: AppState,
    val shell: AppShellState,
    val budgetScoped: BudgetScopedShellState,
    val mobileSession: TandemMobileSession,
    val navigator: ShellNavigator,
    val saveableStateHolder: SaveableStateHolder,
    val uriHandler: UriHandler,
    haptics: TandemHaptics,
) {
    val coroutineScope = navigator.coroutineScope
    val reduceMotion = navigator.reduceMotion
    val navigation = navigator.appNavigation(mobileSession::hasBudget)
    val signInActions = SignInActions(env, state, shell, mobileSession, navigation, coroutineScope, uriHandler)
    val budgetActions = BudgetActions(state, mobileSession, navigation, coroutineScope, haptics)
    val pendingWriteActions = PendingWriteActions(state, mobileSession, coroutineScope)

    val backStack = shell.backStack
    val routeEntry = backStack.last()
    val route = routeEntry.route
    private val transactionSheetIndex = backStack.indexOfLast { it.route.isTransactionForm() }
    val transactionSheetActive = transactionSheetIndex >= 0
    val transactionSheetBaseEntry = backStack.getOrNull(transactionSheetIndex - 1)
    private val pageEntry =
        if (transactionSheetActive && transactionSheetBaseEntry != null) transactionSheetBaseEntry else routeEntry
    private val underFullScreen = backStack.entryUnderFullScreen(pageEntry)

    /** A page drawn over the whole window, header, rail and panes included. */
    val fullScreenEntry = pageEntry.takeIf { underFullScreen != null }
    val backgroundRouteEntry = underFullScreen ?: pageEntry

    /** [routeEntry] as the header, rail and panes see it: a full-screen page leaves them to the one under it. */
    val shellRouteEntry = if (routeEntry == fullScreenEntry) backgroundRouteEntry else routeEntry
    val contentLocked =
        appContentLocked(
            state,
            route,
            env.deviceAuthenticator != null,
            shell.appLockState.unlocked,
            holdsServerOrBudget(state, mobileSession, shell.cacheDiscoveryComplete && shell.sessionRestoreComplete),
        )

    /** Whether the tabs' shortcuts apply: a budget is open and neither the lock nor a full-screen page is over them. */
    val tabsReachable = state.selectedBudgetId.isNotBlank() && !contentLocked && fullScreenEntry == null
}

/** What the shell keeps showing under [page] when it is a full-screen one; null for every other page. */
internal fun List<AppRouteEntry>.entryUnderFullScreen(page: AppRouteEntry): AppRouteEntry? =
    if (page.route.isFullScreen()) take(indexOf(page).coerceAtLeast(0)).lastOrNull { !it.route.isFullScreen() } else null
