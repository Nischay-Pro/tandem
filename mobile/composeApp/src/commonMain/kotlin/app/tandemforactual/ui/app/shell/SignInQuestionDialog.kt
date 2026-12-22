@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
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
    val question = mobileSession.signInQuestion ?: return
    PlansAtRiskDialog(
        state,
        question.atRisk,
        onCancel = { scope.launch { mobileSession.declineSignIn() } },
        onContinue = {
            scope.launch {
                val signedIn = mobileSession.continueSignIn()
                if (signedIn || route != AppRoute.SIGN_IN) state.serverUrl = cleanServerAddress(question.atRisk.serverUrl)
                if (signedIn) {
                    state.actualPassword = ""
                    finishSignIn(state, navigation, added = false)
                } else if (route != AppRoute.SIGN_IN) {
                    mobileSession.signInError?.let { showOnSignInScreen(it, mobileSession, navigation) }
                }
            }
        },
    )
}

/** Opens the sign-in screen, which clears errors as it checks the server's options, and shows [failure] once it has. */
private suspend fun showOnSignInScreen(
    failure: UiText,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    mobileSession.clearActualLoginMethodState()
    navigation.open(AppRoute.SIGN_IN)
    snapshotFlow { mobileSession.actualLoginMethods != null || mobileSession.signInError != null }.first { it }
    if (mobileSession.signInError == null) mobileSession.reportSignInError(failure)
}
