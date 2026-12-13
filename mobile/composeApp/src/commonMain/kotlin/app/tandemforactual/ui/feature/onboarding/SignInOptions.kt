@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.feedback.HelpDisclosure
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_actual_password
import app.tandemforactual.ui.generated.resources.setup_add_your_actual_budget_server
import app.tandemforactual.ui.generated.resources.setup_api_key
import app.tandemforactual.ui.generated.resources.setup_api_key_note
import app.tandemforactual.ui.generated.resources.setup_api_key_placeholder
import app.tandemforactual.ui.generated.resources.setup_checking_sign_in_options
import app.tandemforactual.ui.generated.resources.setup_openid
import app.tandemforactual.ui.generated.resources.setup_password
import app.tandemforactual.ui.generated.resources.setup_server_password_not_set
import app.tandemforactual.ui.generated.resources.setup_sign_in_api_key_help
import app.tandemforactual.ui.generated.resources.setup_sign_in_api_key_question
import app.tandemforactual.ui.generated.resources.setup_sign_in_openid_help
import app.tandemforactual.ui.generated.resources.setup_sign_in_openid_question
import app.tandemforactual.ui.generated.resources.setup_sign_in_password_help
import app.tandemforactual.ui.generated.resources.setup_sign_in_password_question
import app.tandemforactual.ui.generated.resources.setup_tandem_can_t_use_this
import app.tandemforactual.ui.generated.resources.setup_your_password_is_only_used
import org.jetbrains.compose.resources.stringResource

/** The password field or a note about how this server signs people in. */
@Composable
internal fun SignInOptions(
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
            CheckingSignInOptions()
        }

        mobileSession.actualLoginMethods?.bootstrapped == false -> {
            InlineMessage(stringResource(Res.string.setup_server_password_not_set), InlineMessageKind.INFO)
        }

        mobileSession.actualLoginMethods != null -> {
            KnownSignInOptions(state, mobileSession, passwordActive, openIdActive, onSubmitPassword)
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

@Composable
private fun CheckingSignInOptions() {
    val palette = tandemPalette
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

@Composable
private fun KnownSignInOptions(
    state: AppState,
    mobileSession: TandemMobileSession,
    passwordActive: Boolean,
    openIdActive: Boolean,
    onSubmitPassword: () -> Unit,
) {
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
