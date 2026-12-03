@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.export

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
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.api.client.WebDavException
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.LocalLanAccess
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_webdav_check_and_save
import app.tandemforactual.ui.generated.resources.backup_webdav_detail
import app.tandemforactual.ui.generated.resources.backup_webdav_folder_address
import app.tandemforactual.ui.generated.resources.backup_webdav_password_not_saved
import app.tandemforactual.ui.generated.resources.backup_webdav_stop
import app.tandemforactual.ui.generated.resources.backup_webdav_upload
import app.tandemforactual.ui.generated.resources.backup_webdav_username
import app.tandemforactual.ui.generated.resources.setup_password
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Where automatic backups are copied on a WebDAV server, checked before it's saved. */
@Composable
internal fun WebDavBackupDialog(
    visible: Boolean,
    url: String?,
    user: String?,
    onDismiss: () -> Unit,
    onSave: (url: String, user: String, password: String) -> Boolean,
    onRemove: (() -> Unit)?,
) {
    var address by remember(visible) { mutableStateOf(url.orEmpty()) }
    var name by remember(visible) { mutableStateOf(user.orEmpty()) }
    var password by remember(visible) { mutableStateOf("") }
    var checking by remember(visible) { mutableStateOf(false) }
    var problem by remember(visible) { mutableStateOf<UiText?>(null) }
    val scope = rememberCoroutineScope()
    val lanAccess = LocalLanAccess.current
    val canSave = address.isNotBlank() && name.isNotBlank() && password.isNotEmpty()
    val checkAndSave = {
        checking = true
        problem = null
        scope.launch {
            problem =
                try {
                    lanAccess?.request(address.trim())
                    WebDavClient.connect(address.trim(), name.trim(), password).use { it.check() }
                    null
                } catch (error: WebDavException) {
                    error.message?.asUiText()
                }
            checking = false
            if (problem == null && !onSave(address.trim(), name.trim(), password)) {
                problem = uiText(Res.string.backup_webdav_password_not_saved)
            }
        }
        Unit
    }
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.backup_webdav_upload), onClose = onDismiss, leadingIcon = Lucide.Cloud)
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.backup_webdav_check_and_save),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = canSave,
                    loading = checking,
                    onClick = checkAndSave,
                )
                if (onRemove != null) {
                    TandemActionButton(
                        stringResource(Res.string.backup_webdav_stop),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.fillMaxWidth(),
                        onClick = onRemove,
                    )
                }
            },
        ) {
            WebDavBackupFields(
                address = address,
                onAddressChange = { address = it },
                name = name,
                onNameChange = { name = it },
                password = password,
                onPasswordChange = { password = it },
                problem = problem,
                onSubmit = { if (canSave && !checking) checkAndSave() },
            )
        }
    }
}

@Composable
private fun WebDavBackupFields(
    address: String,
    onAddressChange: (String) -> Unit,
    name: String,
    onNameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    problem: UiText?,
    onSubmit: () -> Unit,
) {
    BodyText(stringResource(Res.string.backup_webdav_detail))
    TextFieldCard(
        stringResource(Res.string.backup_webdav_folder_address),
        address,
        onAddressChange,
        TextFieldOptions(
            placeholder = "https://cloud.example/remote.php/dav/files/sam/Tandem",
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                ),
        ),
    )
    TextFieldCard(
        stringResource(Res.string.backup_webdav_username),
        name,
        onNameChange,
        TextFieldOptions(
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                ),
        ),
    )
    TextFieldCard(
        stringResource(Res.string.setup_password),
        password,
        onPasswordChange,
        TextFieldOptions(isSecret = true, onSubmit = onSubmit),
    )
    FieldErrorMessage(problem?.resolve())
}
