@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.tandemforactual.ui.core.format.formatServerHeaders
import app.tandemforactual.ui.core.format.headersProblem
import app.tandemforactual.ui.core.format.parseServerHeaders
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.updateCustomHeaders
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.server_custom_headers
import app.tandemforactual.ui.generated.resources.server_custom_headers_detail
import app.tandemforactual.ui.generated.resources.server_headers_one_per_line
import app.tandemforactual.ui.generated.resources.server_save_headers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The headers sent with every request to this server, editable after signing in. */
@Composable
internal fun CustomHeadersSection(mobileSession: TandemMobileSession) {
    val current = formatServerHeaders(mobileSession.apiClient.customHeaders)
    var text by remember(current) { mutableStateOf(current) }
    val parsed = parseServerHeaders(text)
    val scope = rememberCoroutineScope()
    SectionCard(stringResource(Res.string.server_custom_headers), stringResource(Res.string.server_custom_headers_detail)) {
        SectionCardBody {
            TextFieldCard(
                stringResource(Res.string.server_headers_one_per_line),
                text,
                { text = it },
                TextFieldOptions(
                    placeholder = "CF-Access-Client-Id: …",
                    singleLine = false,
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                        ),
                ),
            )
            parsed.headersProblem()?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
            TandemActionButton(
                stringResource(Res.string.server_save_headers),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                enabled = text != current && parsed.isSuccess,
            ) {
                parsed.getOrNull()?.let { headers -> scope.launch { mobileSession.updateCustomHeaders(headers) } }
            }
        }
    }
}
