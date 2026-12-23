@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.api.client.ActualLoginMethods
import app.tandemforactual.api.client.PresentedCertificate
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.format.parseServerHeaders
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.clearActualLoginMethodState
import app.tandemforactual.ui.core.session.loadActualLoginMethods
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.SetupPrimaryButton
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TouchTarget
import app.tandemforactual.ui.design.buttons.TouchTargetAction
import app.tandemforactual.ui.design.feedback.LabelText
import app.tandemforactual.ui.design.rows.MiddleEllipsisText
import app.tandemforactual.ui.design.templates.OnboardingLayout
import app.tandemforactual.ui.design.templates.SetupHeadline
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_change
import app.tandemforactual.ui.generated.resources.setup_change_server_address
import app.tandemforactual.ui.generated.resources.setup_connection_verified
import app.tandemforactual.ui.generated.resources.setup_continue_with_openid
import app.tandemforactual.ui.generated.resources.setup_edit_address
import app.tandemforactual.ui.generated.resources.setup_not_set
import app.tandemforactual.ui.generated.resources.setup_opening_sign_in
import app.tandemforactual.ui.generated.resources.setup_server_2
import app.tandemforactual.ui.generated.resources.setup_server_is_reachable
import app.tandemforactual.ui.generated.resources.setup_set_server_address
import app.tandemforactual.ui.generated.resources.setup_sign_in
import app.tandemforactual.ui.generated.resources.setup_sign_in_to_actual
import app.tandemforactual.ui.generated.resources.setup_sign_in_with_your_existing
import app.tandemforactual.ui.generated.resources.setup_signing_in
import app.tandemforactual.ui.generated.resources.setup_try_again
import app.tandemforactual.ui.generated.resources.setup_welcome_back
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val LOGIN_METHODS_CHECK_DELAY_MILLIS = 300L

@Composable
internal fun SignInScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onSignIn: () -> Unit,
    onStartOpenIdSignIn: () -> Unit,
    refusedCertificate: (String) -> PresentedCertificate? = ::refusedCertificateFor,
) {
    val scope = rememberCoroutineScope()
    val retryLoginMethods: () -> Unit = {
        scope.launch {
            mobileSession.loadActualLoginMethods(state.serverUrl, parseServerHeaders(state.serverHeaders).getOrDefault(emptyMap()))
        }
    }
    var firstCheckPending by remember(state.serverUrl) { mutableStateOf(true) }
    LaunchedEffect(state.serverUrl) {
        state.actualPassword = ""
        state.signInWithApiKey = false
        mobileSession.clearActualLoginMethodState()
        try {
            if (shouldCheckActualLoginMethods(state.serverUrl, serverUrlFocused = false)) {
                delay(LOGIN_METHODS_CHECK_DELAY_MILLIS)
                mobileSession.loadActualLoginMethods(state.serverUrl, parseServerHeaders(state.serverHeaders).getOrDefault(emptyMap()))
            }
        } finally {
            firstCheckPending = false
        }
    }
    val loginMethods = mobileSession.actualLoginMethods
    val modes = signInModes(loginMethods, state.signInWithApiKey)
    var addingServer by remember { mutableStateOf(mobileSession.addingServer) }
    if (!mobileSession.isFinishingSignIn) addingServer = mobileSession.addingServer
    val recovery = SignInRecovery(refusedCertificate(state.serverUrl), firstCheckPending, retryLoginMethods)
    OnboardingLayout(
        verticalSpacing = TandemSpacing.medium,
        content = {
            SetupStepHeader(step = 2, navigation = navigation, showProgress = addingServer || !signsInAgain(state))
            SetupHeadline(
                stringResource(if (hasOwnBudget(state)) Res.string.setup_welcome_back else Res.string.setup_sign_in_to_actual),
                stringResource(Res.string.setup_sign_in_with_your_existing),
            )
            SampleRemovalNote(state)
            SignInServerRow(state, navigation)
            if (serverAddressIsValid(state.serverUrl)) SignInTransportWarning(state.serverUrl)
            if (loginMethods != null && mobileSession.signInError == null) ServerReachableNote()
            SignInOptions(state, mobileSession, modes.password, modes.openId, recovery) {
                if (!mobileSession.isSignInBusy && state.actualPassword.isNotBlank()) onSignIn()
            }
        },
        actions = {
            SignInActions(
                state,
                mobileSession,
                navigation,
                modes.password,
                modes.openId,
                onSignIn,
                onStartOpenIdSignIn,
                recovery,
            )
        },
    )
}

/** What [SignInOptions] offers besides the password field: the certificate the server was refused for, and retrying. */
internal class SignInRecovery(
    val refusedCertificate: PresentedCertificate?,
    val firstCheckPending: Boolean,
    val onRetry: () -> Unit,
)

/** Whether the server's sign-in options are still being checked, the first check included before it starts. */
internal fun signInOptionsChecking(
    mobileSession: TandemMobileSession,
    recovery: SignInRecovery,
): Boolean = mobileSession.isLoadingLoginMethods || recovery.firstCheckPending

private class SignInModes(
    val password: Boolean,
    val openId: Boolean,
)

private fun signInModes(
    loginMethods: ActualLoginMethods?,
    signInWithApiKey: Boolean,
): SignInModes {
    val bootstrapped = loginMethods?.bootstrapped != false
    val usingKey = bootstrapped && loginMethods?.apiKeys == true && signInWithApiKey
    return SignInModes(
        password = (bootstrapped && loginMethods.active("password")) || usingKey,
        openId = bootstrapped && loginMethods.active("openid") && !usingKey,
    )
}

/** The server being signed in to, with a link to change it. */
@Composable
private fun SignInServerRow(
    state: AppState,
    navigation: AppNavigation,
) {
    val palette = tandemPalette
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            LabelText(stringResource(Res.string.setup_server_2))
            val server = state.serverUrl.takeIf { serverAddressIsValid(it) }
            if (server != null) {
                MiddleEllipsisText(server)
            } else {
                Text(stringResource(Res.string.setup_not_set), color = palette.text, fontSize = TandemTypography.compactBody)
            }
        }
        if (serverAddressIsValid(state.serverUrl)) {
            val change =
                TouchTargetAction(
                    { navigation.open(AppRoute.SERVER_ADDRESS) },
                    onClickLabel = stringResource(Res.string.setup_change_server_address),
                )
            TouchTarget(change) { pressed ->
                Text(
                    stringResource(Res.string.setup_change),
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(TandemShapes.small))
                            .then(pressed)
                            .padding(horizontal = TandemSpacing.small, vertical = TandemSpacing.extraSmall),
                    color = palette.accent,
                    fontSize = TandemTypography.label,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** Confirms the server answered and its sign-in options are known. */
@Composable
private fun ServerReachableNote() {
    val palette = tandemPalette
    Row(
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Check, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.positive)
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(
                stringResource(Res.string.setup_server_is_reachable),
                color = palette.text,
                fontSize = TandemTypography.compactBody,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(Res.string.setup_connection_verified),
                color = palette.muted,
                fontSize = TandemTypography.caption,
            )
        }
    }
}

/** Whether the server signs people in with [method]. */
internal fun ActualLoginMethods?.active(method: String): Boolean =
    this?.availableLoginMethods?.any { it.method == method && it.active } ?: (this?.loginMethod == method)

/** Sign in with a password or OpenID, or set the server address first. */
@Composable
private fun SignInActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    passwordActive: Boolean,
    openIdActive: Boolean,
    onSignIn: () -> Unit,
    onStartOpenIdSignIn: () -> Unit,
    recovery: SignInRecovery,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val signingIn = mobileSession.isSignInBusy
    if (!serverAddressIsValid(state.serverUrl)) {
        SetupPrimaryButton(stringResource(Res.string.setup_set_server_address), modifier = Modifier.fillMaxWidth()) {
            navigation.open(AppRoute.SERVER_ADDRESS)
        }
    }
    if (serverAddressIsValid(state.serverUrl) && passwordActive) {
        SetupPrimaryButton(
            if (signingIn) {
                stringResource(
                    Res.string.setup_signing_in,
                )
            } else {
                stringResource(Res.string.setup_sign_in)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !signingIn && state.actualPassword.isNotBlank(),
            loading = signingIn,
            onClick = {
                keyboard?.hide()
                onSignIn()
            },
        )
    }
    if (serverAddressIsValid(state.serverUrl) && openIdActive) {
        OpenIdSignInButton(signingIn, mobileSession.isFinishingSignIn, primary = !passwordActive, onStartOpenIdSignIn)
    }
    val loginMethodsMissing = mobileSession.actualLoginMethods == null && !signInOptionsChecking(mobileSession, recovery)
    val loginMethodsUnsupported = mobileSession.actualLoginMethods != null && !passwordActive && !openIdActive
    if (serverAddressIsValid(state.serverUrl) && (loginMethodsMissing || loginMethodsUnsupported)) {
        SignInRecoveryActions(navigation, retrying = mobileSession.isLoadingLoginMethods, recovery.onRetry)
    }
}

@Composable
private fun OpenIdSignInButton(
    signingIn: Boolean,
    finishing: Boolean,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val label =
        stringResource(
            when {
                finishing -> Res.string.setup_signing_in
                signingIn -> Res.string.setup_opening_sign_in
                else -> Res.string.setup_continue_with_openid
            },
        )
    if (primary) {
        SetupPrimaryButton(label, modifier = Modifier.fillMaxWidth(), enabled = !signingIn, loading = signingIn, onClick = onClick)
    } else {
        TandemActionButton(
            label,
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !signingIn,
            onClick = onClick,
        )
    }
}

/** After the server didn't answer or wasn't trusted: fix its address or ask it again. */
@Composable
private fun SignInRecoveryActions(
    navigation: AppNavigation,
    retrying: Boolean,
    onRetry: () -> Unit,
) {
    ActionButtonRow {
        TandemActionButton(
            stringResource(Res.string.setup_edit_address),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            onClick = { navigation.open(AppRoute.SERVER_ADDRESS) },
        )
        TandemActionButton(
            stringResource(Res.string.setup_try_again),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !retrying,
            onClick = onRetry,
        )
    }
}

/** Signing in again once setup is done isn't a setup step. */
private fun signsInAgain(state: AppState): Boolean = state.hasCompletedSyncOnboarding && hasOwnBudget(state)

/** Someone who already opened one of their own budgets is coming back; anyone else is signing in for the first time. */
internal fun hasOwnBudget(state: AppState): Boolean = state.selectedBudgetId.isNotBlank() && !isDemoBudgetId(state.selectedBudgetId)
