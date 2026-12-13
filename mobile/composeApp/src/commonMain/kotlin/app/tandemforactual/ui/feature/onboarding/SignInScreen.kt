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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.ActualLoginMethods
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.format.parseServerHeaders
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.clearActualLoginMethodState
import app.tandemforactual.ui.core.session.loadActualLoginMethods
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.buttons.SetupPrimaryButton
import app.tandemforactual.ui.design.buttons.TouchTarget
import app.tandemforactual.ui.design.buttons.TouchTargetAction
import app.tandemforactual.ui.design.feedback.HelpDisclosure
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LabelText
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.rows.MiddleEllipsisText
import app.tandemforactual.ui.design.templates.OnboardingLayout
import app.tandemforactual.ui.design.templates.SetupHeadline
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_actual_password
import app.tandemforactual.ui.generated.resources.setup_add_your_actual_budget_server
import app.tandemforactual.ui.generated.resources.setup_api_key
import app.tandemforactual.ui.generated.resources.setup_api_key_note
import app.tandemforactual.ui.generated.resources.setup_api_key_placeholder
import app.tandemforactual.ui.generated.resources.setup_change
import app.tandemforactual.ui.generated.resources.setup_change_server_address
import app.tandemforactual.ui.generated.resources.setup_checking_sign_in_options
import app.tandemforactual.ui.generated.resources.setup_connection_verified
import app.tandemforactual.ui.generated.resources.setup_continue_with_openid
import app.tandemforactual.ui.generated.resources.setup_edit_address
import app.tandemforactual.ui.generated.resources.setup_not_set
import app.tandemforactual.ui.generated.resources.setup_openid
import app.tandemforactual.ui.generated.resources.setup_opening_sign_in
import app.tandemforactual.ui.generated.resources.setup_password
import app.tandemforactual.ui.generated.resources.setup_server_2
import app.tandemforactual.ui.generated.resources.setup_server_is_reachable
import app.tandemforactual.ui.generated.resources.setup_server_password_not_set
import app.tandemforactual.ui.generated.resources.setup_set_server_address
import app.tandemforactual.ui.generated.resources.setup_sign_in
import app.tandemforactual.ui.generated.resources.setup_sign_in_api_key_help
import app.tandemforactual.ui.generated.resources.setup_sign_in_api_key_question
import app.tandemforactual.ui.generated.resources.setup_sign_in_openid_help
import app.tandemforactual.ui.generated.resources.setup_sign_in_openid_question
import app.tandemforactual.ui.generated.resources.setup_sign_in_password_help
import app.tandemforactual.ui.generated.resources.setup_sign_in_password_question
import app.tandemforactual.ui.generated.resources.setup_sign_in_to_actual
import app.tandemforactual.ui.generated.resources.setup_sign_in_with_your_existing
import app.tandemforactual.ui.generated.resources.setup_signing_in
import app.tandemforactual.ui.generated.resources.setup_tandem_can_t_use_this
import app.tandemforactual.ui.generated.resources.setup_try_again
import app.tandemforactual.ui.generated.resources.setup_welcome_back
import app.tandemforactual.ui.generated.resources.setup_your_password_is_only_used
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SignInScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onSignIn: () -> Unit,
    onStartOpenIdSignIn: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.serverUrl) {
        state.actualPassword = ""
        state.signInWithApiKey = false
        mobileSession.clearActualLoginMethodState()
        if (shouldCheckActualLoginMethods(state.serverUrl, serverUrlFocused = false)) {
            delay(300)
            mobileSession.loadActualLoginMethods(state.serverUrl, parseServerHeaders(state.serverHeaders).getOrDefault(emptyMap()))
        }
    }
    val loginMethods = mobileSession.actualLoginMethods
    val bootstrapped = loginMethods?.bootstrapped != false
    val passwordActive = bootstrapped && loginMethods.active("password")
    val openIdActive = bootstrapped && loginMethods.active("openid")
    val usingKey = bootstrapped && loginMethods?.apiKeys == true && state.signInWithApiKey
    OnboardingLayout(
        verticalSpacing = TandemSpacing.medium,
        content = {
            SetupStepHeader(step = 2, navigation = navigation)
            SetupHeadline(
                stringResource(if (hasOwnBudget(state)) Res.string.setup_welcome_back else Res.string.setup_sign_in_to_actual),
                stringResource(Res.string.setup_sign_in_with_your_existing),
            )
            SignInServerRow(state, navigation)
            if (serverAddressIsValid(state.serverUrl)) SignInTransportWarning(state.serverUrl)
            if (loginMethods != null && mobileSession.signInError == null) ServerReachableNote()
            SignInOptions(state, mobileSession, passwordActive || usingKey, openIdActive && !usingKey) {
                if (!mobileSession.isSigningIn && state.actualPassword.isNotBlank()) onSignIn()
            }
        },
        actions = {
            SignInActions(
                state,
                mobileSession,
                navigation,
                passwordActive || usingKey,
                openIdActive && !usingKey,
                onSignIn,
                onStartOpenIdSignIn,
            ) {
                scope.launch {
                    mobileSession.loadActualLoginMethods(
                        state.serverUrl,
                        parseServerHeaders(state.serverHeaders).getOrDefault(emptyMap()),
                    )
                }
            }
        },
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

/** The password field or a note about how this server signs people in. */
@Composable
private fun SignInOptions(
    state: AppState,
    mobileSession: TandemMobileSession,
    passwordActive: Boolean,
    openIdActive: Boolean,
    onSubmitPassword: () -> Unit,
) {
    val palette = tandemPalette
    when {
        !serverAddressIsValid(state.serverUrl) -> {
            InlineMessage(stringResource(Res.string.setup_add_your_actual_budget_server), InlineMessageKind.INFO)
        }

        mobileSession.isLoadingLoginMethods || (mobileSession.actualLoginMethods == null && mobileSession.signInError == null) -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            ) {
                TandemLoadingIndicator(Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
                Text(
                    stringResource(Res.string.setup_checking_sign_in_options),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
        }

        mobileSession.actualLoginMethods?.bootstrapped == false -> {
            InlineMessage(stringResource(Res.string.setup_server_password_not_set), InlineMessageKind.INFO)
        }

        mobileSession.actualLoginMethods != null -> {
            val methods = mobileSession.actualLoginMethods
            if (methods?.apiKeys == true) SignInMethodSelector(state, methods.active("password"))
            if (passwordActive) SignInCredentialField(state, onSubmitPassword)
            if (openIdActive && !passwordActive) {
                HelpDisclosure(
                    stringResource(Res.string.setup_sign_in_openid_question),
                    stringResource(Res.string.setup_sign_in_openid_help),
                )
            }
            mobileSession.signInError?.let { error -> InlineMessage(error.resolve(), InlineMessageKind.ERROR) }
            mobileSession.credentialStorageError?.let { error -> InlineMessage(error.resolve(), InlineMessageKind.ERROR) }
            if (!passwordActive && !openIdActive) {
                InlineMessage(
                    stringResource(Res.string.setup_tandem_can_t_use_this),
                    InlineMessageKind.INFO,
                )
            }
        }

        mobileSession.signInError != null -> {
            InlineMessage(mobileSession.signInError?.resolve().orEmpty(), InlineMessageKind.ERROR)
            UntrustedCertificateCard(state, mobileSession)
        }

        else -> {
            InlineMessage(
                stringResource(Res.string.setup_tandem_can_t_use_this),
                InlineMessageKind.INFO,
            )
        }
    }
}

/** Whether the server signs people in with [method]. */
private fun ActualLoginMethods?.active(method: String): Boolean =
    this?.availableLoginMethods?.any { it.method == method && it.active } ?: (this?.loginMethod == method)

/** Switches the sign-in field between Actual's own sign-in and an API key made in Actual. */
@Composable
private fun SignInMethodSelector(
    state: AppState,
    passwordActive: Boolean,
) {
    val usual = stringResource(if (passwordActive) Res.string.setup_password else Res.string.setup_openid)
    SegmentedSelector(listOf(usual to !state.signInWithApiKey, stringResource(Res.string.setup_api_key) to state.signInWithApiKey)) {
        state.signInWithApiKey = it == 1
        state.actualPassword = ""
    }
}

/** The server password, or an API key when the sign-in field is switched to one. */
@Composable
private fun SignInCredentialField(
    state: AppState,
    onSubmit: () -> Unit,
) {
    val key = state.signInWithApiKey
    TextFieldCard(
        stringResource(if (key) Res.string.setup_api_key else Res.string.setup_actual_password),
        state.actualPassword,
        { state.actualPassword = it },
        TextFieldOptions(
            placeholder = stringResource(if (key) Res.string.setup_api_key_placeholder else Res.string.setup_password),
            isSecret = true,
            onSubmit = onSubmit,
        ),
    )
    Text(
        stringResource(if (key) Res.string.setup_api_key_note else Res.string.setup_your_password_is_only_used),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
    )
    if (key) {
        HelpDisclosure(stringResource(Res.string.setup_sign_in_api_key_question), stringResource(Res.string.setup_sign_in_api_key_help))
    } else {
        HelpDisclosure(stringResource(Res.string.setup_sign_in_password_question), stringResource(Res.string.setup_sign_in_password_help))
    }
}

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
    onRetryLoginMethods: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    if (!serverAddressIsValid(state.serverUrl)) {
        SetupPrimaryButton(stringResource(Res.string.setup_set_server_address), modifier = Modifier.fillMaxWidth()) {
            navigation.open(AppRoute.SERVER_ADDRESS)
        }
    }
    if (serverAddressIsValid(state.serverUrl) && passwordActive) {
        SetupPrimaryButton(
            if (mobileSession.isSigningIn) {
                stringResource(
                    Res.string.setup_signing_in,
                )
            } else {
                stringResource(Res.string.setup_sign_in)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !mobileSession.isSigningIn && state.actualPassword.isNotBlank(),
            loading = mobileSession.isSigningIn,
            onClick = {
                keyboard?.hide()
                onSignIn()
            },
        )
    }
    if (serverAddressIsValid(state.serverUrl) && openIdActive) {
        if (passwordActive) {
            SecondaryButton(
                if (mobileSession.isSigningIn) {
                    stringResource(
                        Res.string.setup_opening_sign_in,
                    )
                } else {
                    stringResource(Res.string.setup_continue_with_openid)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !mobileSession.isSigningIn,
                onClick = onStartOpenIdSignIn,
            )
        } else {
            SetupPrimaryButton(
                if (mobileSession.isSigningIn) {
                    stringResource(
                        Res.string.setup_opening_sign_in,
                    )
                } else {
                    stringResource(Res.string.setup_continue_with_openid)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !mobileSession.isSigningIn,
                loading = mobileSession.isSigningIn,
                onClick = onStartOpenIdSignIn,
            )
        }
    }
    val loginMethodsMissing = mobileSession.actualLoginMethods == null && mobileSession.signInError != null
    val loginMethodsUnsupported = mobileSession.actualLoginMethods != null && !passwordActive && !openIdActive
    if (serverAddressIsValid(state.serverUrl) && (loginMethodsMissing || loginMethodsUnsupported)) {
        SignInRecoveryActions(navigation, retrying = mobileSession.isLoadingLoginMethods, onRetryLoginMethods)
    }
}

/** After the server didn't answer or wasn't trusted: fix its address or ask it again. */
@Composable
private fun SignInRecoveryActions(
    navigation: AppNavigation,
    retrying: Boolean,
    onRetry: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SecondaryButton(
            stringResource(Res.string.setup_edit_address),
            modifier = Modifier.weight(1f),
            onClick = { navigation.open(AppRoute.SERVER_ADDRESS) },
        )
        SecondaryButton(
            stringResource(Res.string.setup_try_again),
            modifier = Modifier.weight(1f),
            enabled = !retrying,
            onClick = onRetry,
        )
    }
}

/** Someone who already opened one of their own budgets is coming back; anyone else is signing in for the first time. */
internal fun hasOwnBudget(state: AppState): Boolean = state.selectedBudgetId.isNotBlank() && !isDemoBudgetId(state.selectedBudgetId)
