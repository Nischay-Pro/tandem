@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.clearActualLoginMethodState
import app.tandemforactual.ui.core.session.continueSignIn
import app.tandemforactual.ui.core.session.declineSignIn
import app.tandemforactual.ui.core.session.reportSignInError
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.onboarding.PlansAtRiskDialog
import app.tandemforactual.ui.feature.onboarding.cleanServerAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Asks about plans a sign-in would delete, wherever it was started: a password, an API key, the browser or app start. A
 * sign-in that then fails says why on the sign-in screen, opened from any other [route].
 */
@Composable
internal fun SignInQuestionDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    route: AppRoute,
    scope: CoroutineScope,
) {
    val currentRoute by rememberUpdatedState(route)
    val question = mobileSession.signInQuestion ?: return
    PlansAtRiskDialog(
        state,
        question.atRisk,
        onCancel = { scope.launch { mobileSession.declineSignIn() } },
        onContinue = {
            scope.launch {
                val signedIn = mobileSession.holdSignInPage({ it }) { continueSignIn() }
                if (signedIn || route != AppRoute.SIGN_IN) state.serverUrl = cleanServerAddress(question.atRisk.serverUrl)
                if (signedIn) {
                    state.actualPassword = ""
                    finishSignIn(state, navigation, added = false)
                } else if (route != AppRoute.SIGN_IN) {
                    mobileSession.signInError?.let { showOnSignInScreen(it, state, mobileSession, navigation) { currentRoute } }
                }
            }
        },
    )
}

/** Opens the sign-in screen, which clears errors as it checks the server's options, and shows [failure] once it has, unless the person left. */
private suspend fun showOnSignInScreen(
    failure: UiText,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    route: () -> AppRoute,
) {
    mobileSession.clearActualLoginMethodState()
    val address = state.serverUrl
    openUntilShown(navigation, route)
    val left = { route() != AppRoute.SIGN_IN || state.serverUrl != address }
    snapshotFlow { left() || mobileSession.actualLoginMethods != null || mobileSession.signInError != null }.first { it }
    if (!left() && mobileSession.signInError == null) mobileSession.reportSignInError(failure)
}

/** Asks for the sign-in screen again while another page change still turns the request away, until any page has opened. */
private suspend fun openUntilShown(
    navigation: AppNavigation,
    route: () -> AppRoute,
) {
    val from = route()
    repeat(OPEN_ATTEMPTS) {
        navigation.open(AppRoute.SIGN_IN)
        if (withTimeoutOrNull(OPEN_RETRY_MILLIS) { snapshotFlow(route).first { it != from } } != null) return
    }
}

private const val OPEN_ATTEMPTS = 3
private const val OPEN_RETRY_MILLIS = 600L
