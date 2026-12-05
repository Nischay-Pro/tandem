@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.LocalLanAccess
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.configureLocalServer
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.PrimaryButton
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.server_checking
import app.tandemforactual.ui.generated.resources.server_local_address
import app.tandemforactual.ui.generated.resources.server_local_address_confirmed
import app.tandemforactual.ui.generated.resources.server_local_address_explainer
import app.tandemforactual.ui.generated.resources.server_local_address_unconfirmed
import app.tandemforactual.ui.generated.resources.server_remove_local_address
import app.tandemforactual.ui.generated.resources.server_save_and_check
import app.tandemforactual.ui.generated.resources.server_your_server_address
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LocalServerAddressScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val scope = rememberCoroutineScope()
    val lanAccess = LocalLanAccess.current
    var address by rememberSaveable { mutableStateOf(state.localServerUrl) }
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf<Boolean?>(null) }
    PageColumn {
        val mainAddress = state.serverUrl.ifBlank { stringResource(Res.string.server_your_server_address) }
        InfoBubble(stringResource(Res.string.server_local_address_explainer, mainAddress))
        TextFieldCard(
            stringResource(Res.string.server_local_address),
            address,
            {
                address = it
                checked = null
            },
            TextFieldOptions(
                placeholder = "http://192.168.1.10:19753",
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                    ),
            ),
        )
        FieldErrorMessage(mobileSession.localServerError?.resolve())
        when (checked) {
            true -> {
                InlineMessage(stringResource(Res.string.server_local_address_confirmed), InlineMessageKind.SUCCESS)
            }

            false -> {
                if (mobileSession.localServerError == null) {
                    InlineMessage(
                        stringResource(Res.string.server_local_address_unconfirmed),
                        InlineMessageKind.INFO,
                    )
                }
            }

            null -> {
                Unit
            }
        }
        PrimaryButton(
            stringResource(if (checking) Res.string.server_checking else Res.string.server_save_and_check),
            enabled = address.isNotBlank() && !checking,
            loading = checking,
        ) {
            checking = true
            scope.launch {
                try {
                    val saved = address.trim()
                    lanAccess?.request(saved)
                    checked = mobileSession.configureLocalServer(saved)
                    if (mobileSession.localServerError == null) state.localServerUrl = saved
                } finally {
                    checking = false
                }
            }
        }
        if (state.localServerUrl.isNotBlank()) {
            SecondaryButton(stringResource(Res.string.server_remove_local_address)) {
                state.localServerUrl = ""
                address = ""
                checked = null
                scope.launch { mobileSession.configureLocalServer(null) }
            }
        }
    }
}
