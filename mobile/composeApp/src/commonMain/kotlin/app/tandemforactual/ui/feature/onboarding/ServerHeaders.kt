@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.tandemforactual.ui.core.format.headersProblem
import app.tandemforactual.ui.core.format.parseServerHeaders
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.HelpDisclosure
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.server_custom_headers
import app.tandemforactual.ui.generated.resources.server_headers_one_per_line
import app.tandemforactual.ui.generated.resources.setup_custom_headers_detail
import app.tandemforactual.ui.generated.resources.setup_custom_headers_help
import app.tandemforactual.ui.generated.resources.setup_custom_headers_question
import org.jetbrains.compose.resources.stringResource

/** Extra headers some access proxies need on every request, entered before signing in and kept with the sign-in. */
@Composable
internal fun ServerHeadersField(state: AppState) {
    var open by rememberSaveable { mutableStateOf(state.serverHeaders.isNotBlank()) }
    ToggleRow(stringResource(Res.string.server_custom_headers), stringResource(Res.string.setup_custom_headers_detail), open) {
        open = it
        if (!it) state.serverHeaders = ""
    }
    HelpDisclosure(stringResource(Res.string.setup_custom_headers_question), stringResource(Res.string.setup_custom_headers_help))
    AnimatedReveal(visible = open) {
        TextFieldCard(
            stringResource(Res.string.server_headers_one_per_line),
            state.serverHeaders,
            { state.serverHeaders = it },
            TextFieldOptions(
                placeholder = "CF-Access-Client-Id: …",
                singleLine = false,
                isSecret = false,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                    ),
            ),
        )
    }
    parseServerHeaders(state.serverHeaders).headersProblem()?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
}

/** Changes the typed server address, dropping headers typed for another host so they're never sent to this one. */
internal fun changeServerAddress(
    state: AppState,
    address: String,
) {
    if (serverAddressHost(address) != serverAddressHost(state.serverUrl)) state.serverHeaders = ""
    state.serverUrl = address
}
