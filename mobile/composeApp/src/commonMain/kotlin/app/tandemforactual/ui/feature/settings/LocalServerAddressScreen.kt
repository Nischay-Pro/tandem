@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.LocalLanAccess
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.configureLocalServer
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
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
import app.tandemforactual.ui.generated.resources.server_local_http_cancel
import app.tandemforactual.ui.generated.resources.server_local_http_check
import app.tandemforactual.ui.generated.resources.server_local_http_confirm
import app.tandemforactual.ui.generated.resources.server_local_http_https
import app.tandemforactual.ui.generated.resources.server_local_http_title
import app.tandemforactual.ui.generated.resources.server_local_http_unencrypted
import app.tandemforactual.ui.generated.resources.server_remove_local_address
import app.tandemforactual.ui.generated.resources.server_save_and_check
import app.tandemforactual.ui.generated.resources.server_your_server_address
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
private fun LocalAddressField(
    address: String,
    onChange: (String) -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.server_local_address),
        address,
        onChange,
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
}

@Composable
internal fun LocalServerAddressScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val scope = rememberCoroutineScope()
    val lanAccess = LocalLanAccess.current
    var address by rememberSaveable { mutableStateOf(mobileSession.localServerAddress) }
    val check = remember { LocalAddressCheck() }
    var checked by remember { mutableStateOf<Boolean?>(null) }
    var confirmingHttp by remember { mutableStateOf(false) }

    val keep = { url: String -> state.localServerUrl = url }

    fun save() {
        val run = check.begin() ?: return
        val saved = address.trim()
        scope.launch {
            try {
                lanAccess?.request(saved)
                mobileSession.finishing("", notice = { mobileSession.localRefusal() }) {
                    val reachable = mobileSession.configureLocalServer(saved)
                    val accepted = mobileSession.localServerError == null
                    if (check.isCurrent(run)) {
                        checked = reachable
                        // The session's own: another page may have removed or replaced the address while this check ran.
                        if (accepted) keep(mobileSession.localServerAddress)
                    }
                    accepted
                }
            } finally {
                check.finish()
            }
        }
    }
    val checking = check.checking
    PageColumn {
        val mainAddress = state.serverUrl.ifBlank { stringResource(Res.string.server_your_server_address) }
        InfoBubble(stringResource(Res.string.server_local_address_explainer, mainAddress))
        LocalAddressField(address) {
            address = it
            checked = null
        }
        FieldErrorMessage(mobileSession.localServerError?.resolve())
        LocalAddressCheckResult(checked, mobileSession.localServerError == null)
        TandemActionButton(
            stringResource(if (checking) Res.string.server_checking else Res.string.server_save_and_check),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = address.isNotBlank() && !checking,
            loading = checking,
        ) {
            if (address.trim().startsWith("http://", ignoreCase = true)) {
                confirmingHttp = true
            } else {
                save()
            }
        }
        if (mobileSession.localServerAddress.isNotBlank()) {
            TandemActionButton(
                stringResource(Res.string.server_remove_local_address),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                enabled = !checking,
            ) {
                check.discard()
                state.localServerUrl = ""
                address = ""
                checked = null
                scope.launch { mobileSession.removeLocalAddress() }
            }
        }
    }
    if (confirmingHttp) {
        UnencryptedLocalAddressDialog({ confirmingHttp = false }) {
            confirmingHttp = false
            save()
        }
    }
}

private fun TandemMobileSession.localRefusal() = localServerError ?: uiText(Res.string.session_change_save_failed)

private suspend fun TandemMobileSession.removeLocalAddress() {
    finishing("", notice = { localRefusal() }) {
        configureLocalServer(null)
        localServerError == null
    }
}

/** One local address check at a time; a check that ends after the address was removed is ignored. */
internal class LocalAddressCheck {
    var checking by mutableStateOf(false)
        private set
    private var run = 0

    fun begin(): Int? {
        if (checking) return null
        checking = true
        return ++run
    }

    fun isCurrent(id: Int): Boolean = id == run

    fun finish() {
        checking = false
    }

    fun discard() {
        run++
    }
}

@Composable
private fun LocalAddressCheckResult(
    checked: Boolean?,
    valid: Boolean,
) {
    when (checked) {
        true -> {
            InlineMessage(stringResource(Res.string.server_local_address_confirmed), InlineMessageKind.SUCCESS)
        }

        false -> {
            if (valid) InlineMessage(stringResource(Res.string.server_local_address_unconfirmed), InlineMessageKind.INFO)
        }

        null -> {}
    }
}

/** Asks before saving an http:// local address, whose sign-in others nearby could read on other networks. */
@Composable
private fun UnencryptedLocalAddressDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        stringResource(Res.string.server_local_http_title),
        stringResource(Res.string.server_local_http_unencrypted),
        stringResource(Res.string.server_local_http_confirm),
        stringResource(Res.string.server_local_http_cancel),
        content = {
            BodyText(stringResource(Res.string.server_local_http_check))
            BodyText(stringResource(Res.string.server_local_http_https))
        },
        onDismissRequest = onDismissRequest,
        onConfirm = onConfirm,
    )
}
