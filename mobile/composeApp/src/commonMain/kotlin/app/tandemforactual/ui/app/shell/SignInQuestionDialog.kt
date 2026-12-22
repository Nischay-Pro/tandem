@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.continueSignIn
import app.tandemforactual.ui.core.session.declineSignIn
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.onboarding.PlansAtRiskDialog
import app.tandemforactual.ui.feature.onboarding.cleanServerAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Asks about plans a sign-in would delete, wherever it was started: a password, an API key, the browser or app start. */
@Composable
internal fun SignInQuestionDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
) {
    val question = mobileSession.signInQuestion ?: return
    PlansAtRiskDialog(
        state,
        question.atRisk,
        onCancel = { scope.launch { mobileSession.declineSignIn() } },
        onContinue = {
            scope.launch {
                if (mobileSession.continueSignIn()) {
                    state.serverUrl = cleanServerAddress(question.atRisk.serverUrl)
                    state.actualPassword = ""
                    finishSignIn(state, navigation, added = false)
                }
            }
        },
    )
}
