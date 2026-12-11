@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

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
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.api.client.WebDavException
import app.tandemforactual.api.client.WebDavProblem
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.LanAccess
import app.tandemforactual.ui.core.session.LocalLanAccess
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.backup_webdav_check_and_save
import app.tandemforactual.ui.generated.resources.backup_webdav_create_folder_failed
import app.tandemforactual.ui.generated.resources.backup_webdav_delete_failed
import app.tandemforactual.ui.generated.resources.backup_webdav_detail
import app.tandemforactual.ui.generated.resources.backup_webdav_folder_address
import app.tandemforactual.ui.generated.resources.backup_webdav_insecure_address
import app.tandemforactual.ui.generated.resources.backup_webdav_list_failed
import app.tandemforactual.ui.generated.resources.backup_webdav_open_folder_failed
import app.tandemforactual.ui.generated.resources.backup_webdav_password_not_saved
import app.tandemforactual.ui.generated.resources.backup_webdav_shared_note
import app.tandemforactual.ui.generated.resources.backup_webdav_sign_in_rejected
import app.tandemforactual.ui.generated.resources.backup_webdav_stop
import app.tandemforactual.ui.generated.resources.backup_webdav_stop_message
import app.tandemforactual.ui.generated.resources.backup_webdav_stop_title
import app.tandemforactual.ui.generated.resources.backup_webdav_unreachable
import app.tandemforactual.ui.generated.resources.backup_webdav_upload
import app.tandemforactual.ui.generated.resources.backup_webdav_upload_failed
import app.tandemforactual.ui.generated.resources.backup_webdav_username
import app.tandemforactual.ui.generated.resources.setup_password
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Sets up the WebDAV folder that automatic backups and planning sync share, saving its password on this device. Only
 * where [removable], it can also be forgotten.
 */
@Composable
internal fun WebDavFolderSetup(
    visible: Boolean,
    settings: AutomaticBackupSettings,
    secrets: BackupSecrets?,
    removable: Boolean,
    onClose: () -> Unit,
    update: ((AutomaticBackupSettings) -> AutomaticBackupSettings) -> Unit,
) {
    WebDavBackupDialog(
        visible,
        settings.webDavUrl,
        settings.webDavUser,
        onDismiss = onClose,
        onSave = { url, user, password ->
            val saved = secrets?.setWebDavPassword(password) == true
            if (saved) {
                onClose()
                update { it.copy(webDavUrl = url, webDavUser = user) }
            }
            saved
        },
        onRemove =
            settings.webDavUrl?.takeIf { removable }?.let {
                {
                    onClose()
                    runCatching { secrets?.webDavPassword?.clear() }
                    update { it.copy(webDavUrl = null, webDavUser = null) }
                }
            },
    )
}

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
    var address by rememberSaveable(visible) { mutableStateOf(url.orEmpty()) }
    var name by rememberSaveable(visible) { mutableStateOf(user.orEmpty()) }
    var password by remember(visible) { mutableStateOf("") }
    var checking by remember(visible) { mutableStateOf(false) }
    var problem by remember(visible) { mutableStateOf<UiText?>(null) }
    val scope = rememberCoroutineScope()
    val lanAccess = LocalLanAccess.current
    val canSave = address.isNotBlank() && name.isNotBlank() && password.isNotEmpty()
    val checkAndSave = checkAndSave@{
        if (checking) return@checkAndSave
        val checkedAddress = address.trim()
        val checkedName = name.trim()
        val checkedPassword = password
        checking = true
        problem = null
        scope.launch {
            try {
                problem = checkWebDavFolder(lanAccess, checkedAddress, checkedName, checkedPassword)
                if (problem == null && !onSave(checkedAddress, checkedName, checkedPassword)) {
                    problem = uiText(Res.string.backup_webdav_password_not_saved)
                }
            } finally {
                checking = false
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
                    ConfirmedDestructiveButton(
                        stringResource(Res.string.backup_webdav_stop),
                        DestructiveConfirmation(
                            stringResource(Res.string.backup_webdav_stop_title),
                            stringResource(Res.string.backup_webdav_stop_message),
                            stringResource(Res.string.backup_webdav_stop),
                            stringResource(Res.string.accounts_cancel),
                        ),
                        Modifier.fillMaxWidth(),
                        enabled = !checking,
                        onConfirm = onRemove,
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
    BodyText(stringResource(Res.string.backup_webdav_shared_note))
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

/** Signs in to the WebDAV folder, returning what went wrong or null when it can be used. */
private suspend fun checkWebDavFolder(
    lanAccess: LanAccess?,
    address: String,
    name: String,
    password: String,
): UiText? =
    try {
        lanAccess?.request(address)
        WebDavClient.connect(address, name, password).use { it.check() }
        null
    } catch (error: CancellationException) {
        throw error
    } catch (error: WebDavException) {
        webDavProblemText(error.problem)
    } catch (_: Exception) {
        webDavProblemText(WebDavProblem.UNREACHABLE)
    }

/** What went wrong with the WebDAV server, in the person's language. */
internal fun webDavProblemText(problem: WebDavProblem): UiText =
    uiText(
        when (problem) {
            WebDavProblem.INSECURE_ADDRESS -> Res.string.backup_webdav_insecure_address
            WebDavProblem.UNREACHABLE -> Res.string.backup_webdav_unreachable
            WebDavProblem.SIGN_IN_REJECTED -> Res.string.backup_webdav_sign_in_rejected
            WebDavProblem.CREATE_FOLDER -> Res.string.backup_webdav_create_folder_failed
            WebDavProblem.OPEN_FOLDER -> Res.string.backup_webdav_open_folder_failed
            WebDavProblem.UPLOAD -> Res.string.backup_webdav_upload_failed
            WebDavProblem.LIST_FOLDER -> Res.string.backup_webdav_list_failed
            WebDavProblem.DELETE_OLD -> Res.string.backup_webdav_delete_failed
        },
    )
