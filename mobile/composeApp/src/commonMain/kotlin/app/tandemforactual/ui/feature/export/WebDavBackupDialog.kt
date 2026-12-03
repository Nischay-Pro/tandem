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
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch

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
    var problem by remember(visible) { mutableStateOf<String?>(null) }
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
                    error.message
                }
            checking = false
            if (problem == null && !onSave(address.trim(), name.trim(), password)) {
                problem = "Couldn’t save the password on this device. Try again."
            }
        }
        Unit
    }
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader("Upload to WebDAV", onClose = onDismiss, leadingIcon = Lucide.Cloud)
            },
            actions = {
                TandemActionButton(
                    "Check and save",
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = canSave,
                    loading = checking,
                    onClick = checkAndSave,
                )
                if (onRemove != null) {
                    TandemActionButton("Stop uploading", TandemActionButtonTone.NEUTRAL, Modifier.fillMaxWidth(), onClick = onRemove)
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
    problem: String?,
    onSubmit: () -> Unit,
) {
    BodyText("Each backup is also copied to this folder, such as one on Nextcloud or a NAS. Old copies are removed too.")
    TextFieldCard(
        "Folder address",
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
        "Username",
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
    TextFieldCard("Password", password, onPasswordChange, TextFieldOptions(isSecret = true, onSubmit = onSubmit))
    FieldErrorMessage(problem)
}
