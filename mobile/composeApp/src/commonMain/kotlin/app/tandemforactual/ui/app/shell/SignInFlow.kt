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

/** Finishes pointing the app at the signed-in server when the app closed part way through a switch. */
@Composable
internal fun SwitchedSelectionEffect(
    state: AppState,
    shell: AppShellState,
    mobileSession: TandemMobileSession,
) {
    LaunchedEffect(shell.sessionRestoreComplete, state.settingsStorageReady, state.selectedBudgetId) {
        val ready = shell.sessionRestoreComplete && state.settingsStorageReady && mobileSession.isAuthenticated
        if (ready && state.selectedBudgetId in mobileSession.budgetsFromOtherServers()) {
            val serverUrl = mobileSession.apiClient.currentServerUrl.orEmpty()
            useSwitchedServer(state, SwitchedServer(serverUrl, mobileSession.localServerAddress))
        }
    }
}

internal fun useSwitchedServer(
    state: AppState,
    switched: SwitchedServer,
) {
    state.serverUrl = cleanServerAddress(switched.serverUrl)
    state.serverHeaders = ""
    state.localServerUrl = switched.localServerUrl
    state.pendingBudgetSelectionOrigin = null
    state.selectedBudget = ""
    state.selectedBudgetId = ""
    state.selectedBudgetEncrypted = false
    state.encryptedPassword = ""
    state.budgetDisplaySettings = null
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
                val outcome = mobileSession.completeOpenIdReturn(state.serverUrl, answer.token, answer.state)
                if (outcome != OpenIdReturn.FAILED) finishSignIn(state, navigation, added = outcome == OpenIdReturn.ADDED_SERVER)
            }
        }
    }
}

/** Goes on to choose a budget after signing in, or back to Switch budget after [added] another server. */
internal fun finishSignIn(
    state: AppState,
    navigation: AppNavigation,
    added: Boolean,
) {
    state.recentServerUrls = rememberRecentServerAddress(state.recentServerUrls, state.serverUrl)
    if (added) {
        navigation.backToList()
    } else {
        navigation.reset(AppRoute.BUDGET_CHOOSER)
    }
}
