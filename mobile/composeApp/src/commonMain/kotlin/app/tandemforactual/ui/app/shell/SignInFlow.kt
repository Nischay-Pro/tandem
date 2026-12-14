@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.app.AuthReturnEvents
import app.tandemforactual.ui.core.format.parseServerHeaders
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.actualOpenIdReturn
import app.tandemforactual.ui.core.session.completeActualOpenIdSignIn
import app.tandemforactual.ui.core.session.completeAddServerOpenId
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.onboarding.rememberRecentServerAddress

/** Finishes an OpenID sign-in when the browser hands the auth callback back to the app. */
@Composable
internal fun OpenIdReturnEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    LaunchedEffect(mobileSession, state.serverUrl) {
        AuthReturnEvents.uri.collect { returnUri ->
            if (returnUri != null) {
                AuthReturnEvents.clear(returnUri)
                val callback = actualOpenIdReturn(returnUri)
                if (callback != null) {
                    val signedIn =
                        if (state.addingServer) {
                            val headers = parseServerHeaders(state.serverHeaders).getOrDefault(emptyMap())
                            mobileSession.completeAddServerOpenId(state.serverUrl, callback.code, callback.state, headers)
                        } else {
                            mobileSession.completeActualOpenIdSignIn(state.serverUrl, callback.code, callback.state)
                        }
                    if (signedIn) finishSignIn(state, navigation)
                }
            }
        }
    }
}

/** After adding another server, goes back to Switch budget, where its budgets now show. */
internal fun finishSignIn(
    state: AppState,
    navigation: AppNavigation,
) {
    state.recentServerUrls = rememberRecentServerAddress(state.recentServerUrls, state.serverUrl)
    if (state.addingServer) {
        state.addingServer = false
        navigation.backToList()
    } else {
        navigation.reset(AppRoute.BUDGET_CHOOSER)
    }
}
