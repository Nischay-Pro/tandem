@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.core.session.OpenIdReturn
import app.tandemforactual.ui.core.session.OpenIdReturns
import app.tandemforactual.ui.core.session.SwitchedServer
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetsFromOtherServers
import app.tandemforactual.ui.core.session.completeOpenIdReturn
import app.tandemforactual.ui.core.session.lostOpenIdSignIn
import app.tandemforactual.ui.core.session.stopActualOpenIdSignIn
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.isSetupRoute
import app.tandemforactual.ui.feature.onboarding.abandonedServerAddressFix
import app.tandemforactual.ui.feature.onboarding.cleanServerAddress
import app.tandemforactual.ui.feature.onboarding.rememberRecentServerAddress
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_in_not_finished
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Points the app's settings at the server a switch signed in to, from inside the switch, so a closed screen can't skip it. */
@Composable
internal fun ServerSwitchEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    DisposableEffect(state, mobileSession) {
        mobileSession.onServerSwitched = { switched -> useSwitchedServer(state, switched) }
        onDispose { mobileSession.onServerSwitched = {} }
    }
}

/**
 * Closes a selected budget that is kept under another sign-in: after someone else signs in, after signing out of a server
 * with separate people, or when the app closed part way through a server switch.
 */
@Composable
internal fun HiddenSelectionEffect(ctx: ShellContext) {
    val state = ctx.state
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    OwnerChangeEffect(state, mobileSession, ctx.env.onBudgetOwnerChanged)
    LaunchedEffect(shell.sessionRestoreComplete, state.settingsStorageReady, state.selectedBudgetId, mobileSession.otherServerBudgetIds) {
        val ready = shell.sessionRestoreComplete && state.settingsStorageReady
        if (ready && state.selectedBudgetId in mobileSession.budgetsFromOtherServers()) {
            clearSelection(state)
            mobileSession.apiClient.currentServerUrl?.let { serverUrl ->
                useSwitchedServer(state, SwitchedServer(serverUrl, mobileSession.localServerAddress))
            }
            leaveHiddenBudget(ctx.route, mobileSession, ctx.navigation)
        }
    }
    LaunchedEffect(mobileSession.hiddenSignOuts) {
        if (mobileSession.hiddenSignOuts == 0) return@LaunchedEffect
        clearSelection(state)
        leaveHiddenBudget(ctx.route, mobileSession, ctx.navigation)
    }
}

/** Drops the last person's planning inputs and the budgets named to Shortcuts once the budgets are someone else's, open or not. */
@Composable
internal fun OwnerChangeEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    onBudgetOwnerChanged: (() -> Unit)?,
) {
    DisposableEffect(state, mobileSession, onBudgetOwnerChanged) {
        mobileSession.onOwnerChanged = {
            state.planningInputsByBudget = emptyMap()
            state.automationBudgets = ""
            onBudgetOwnerChanged?.invoke()
        }
        onDispose { mobileSession.onOwnerChanged = {} }
    }
}

/** Goes to choose a budget, or to sign in, from a page of a budget that no longer shows. */
internal fun leaveHiddenBudget(
    route: AppRoute,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    if (route == AppRoute.STARTUP || route.isSetupRoute()) return
    if (mobileSession.isAuthenticated) {
        navigation.reset(AppRoute.BUDGET_CHOOSER)
    } else {
        navigation.reset(AppRoute.WELCOME)
        if (mobileSession.savedServers.isNotEmpty()) navigation.open(AppRoute.SWITCH_BUDGET)
    }
}

internal fun useSwitchedServer(
    state: AppState,
    switched: SwitchedServer,
) {
    state.serverUrl = cleanServerAddress(switched.serverUrl)
    state.serverHeaders = ""
    state.localServerUrl = switched.localServerUrl
    clearSelection(state)
}

private fun clearSelection(state: AppState) {
    state.planningInputsByBudget = emptyMap()
    state.pendingBudgetSelectionOrigin = null
    state.selectedBudget = ""
    state.selectedBudgetId = ""
    state.selectedBudgetEncrypted = false
    state.encryptedPassword = ""
    state.budgetDisplaySettings = null
}

/**
 * Finishes a sign-in with its page, if one is on screen, held as it is. One that [succeeded] leaves it held until
 * [ReleaseSignInPage] sees it gone.
 */
internal suspend fun <T> TandemMobileSession.holdSignInPage(
    succeeded: (T) -> Boolean,
    finish: suspend TandemMobileSession.() -> T,
): T {
    isFinishingSignIn = signInPagesShown > 0
    var leaving = false
    try {
        return finish().also { leaving = succeeded(it) }
    } finally {
        if (!leaving) isFinishingSignIn = false
    }
}

/** Tells that a sign-in page is on screen, and ends the hold on it once it has left, its closing animation included. */
@Composable
internal fun ReleaseSignInPage(mobileSession: TandemMobileSession) {
    DisposableEffect(mobileSession) {
        mobileSession.signInPagesShown += 1
        onDispose {
            mobileSession.signInPagesShown -= 1
            if (mobileSession.signInPagesShown == 0) mobileSession.isFinishingSignIn = false
        }
    }
}

/** The signed-in server's address to put back after a server change was left, once no page still shows the other one. */
internal fun serverAddressToPutBack(
    route: AppRoute,
    typed: String,
    mobileSession: TandemMobileSession,
): String? {
    val connected = mobileSession.apiClient.currentServerUrl.takeIf { mobileSession.isAuthenticated && !mobileSession.isFinishingSignIn }
    return abandonedServerAddressFix(route, typed, connected)
}

/** Finishes an OpenID sign-in when the browser brings its answer back, once the session is restored. */
@Composable
internal fun OpenIdReturnEffect(
    state: AppState,
    shell: AppShellState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    LaunchedEffect(mobileSession, state.serverUrl) {
        snapshotFlow { shell.sessionRestoreComplete }.first { it }
        launch {
            snapshotFlow { mobileSession.actualLoginMethods != null }.first { it }
            if (mobileSession.lostOpenIdSignIn()) mobileSession.stopActualOpenIdSignIn(Res.string.session_sign_in_not_finished)
        }
        OpenIdReturns.answer.collect { answer ->
            if (answer != null) {
                OpenIdReturns.take(answer)
                val outcome =
                    mobileSession.holdSignInPage({ it != OpenIdReturn.FAILED }) {
                        completeOpenIdReturn(state.serverUrl, answer.token, answer.state)
                    }
                if (outcome != OpenIdReturn.FAILED) finishSignIn(state, navigation, added = outcome == OpenIdReturn.ADDED_SERVER)
            }
        }
    }
}

/** Goes on to [AppNavigation.afterSignIn] after signing in, or back to Switch budget after [added] another server. */
internal fun finishSignIn(
    state: AppState,
    navigation: AppNavigation,
    added: Boolean,
) {
    state.recentServerUrls = rememberRecentServerAddress(state.recentServerUrls, state.serverUrl)
    if (added) {
        navigation.backToList()
    } else {
        navigation.afterSignIn()
    }
}
