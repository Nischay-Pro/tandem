@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.export

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_change_passphrase
import app.tandemforactual.ui.generated.resources.backup_encrypt
import app.tandemforactual.ui.generated.resources.backup_encrypt_always_on
import app.tandemforactual.ui.generated.resources.backup_encrypt_off
import app.tandemforactual.ui.generated.resources.backup_encrypt_on
import app.tandemforactual.ui.generated.resources.backup_encrypt_unavailable
import app.tandemforactual.ui.generated.resources.backup_encrypted_budget_reason
import app.tandemforactual.ui.generated.resources.backup_encryption_section
import app.tandemforactual.ui.generated.resources.backup_passphrase
import app.tandemforactual.ui.generated.resources.backup_passphrase_confirm
import app.tandemforactual.ui.generated.resources.backup_passphrase_intro
import app.tandemforactual.ui.generated.resources.backup_passphrase_mismatch
import app.tandemforactual.ui.generated.resources.backup_passphrase_too_short
import app.tandemforactual.ui.generated.resources.backup_set_passphrase
import app.tandemforactual.ui.generated.resources.backup_set_passphrase_detail
import app.tandemforactual.ui.generated.resources.backup_stop_encrypting
import app.tandemforactual.ui.generated.resources.backup_stop_encrypting_keep
import app.tandemforactual.ui.generated.resources.backup_stop_encrypting_message
import app.tandemforactual.ui.generated.resources.backup_stop_encrypting_title
import app.tandemforactual.ui.generated.resources.tap_to_pay_save
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal const val MIN_PASSPHRASE = 8

/**
 * The one passphrase every backup, made now or automatically, is encrypted with. It lives in the device's secure store;
 * an end-to-end encrypted budget can't turn encryption off.
 */
internal class BackupEncryption(
    private val secrets: BackupSecrets?,
    val budgetEncrypted: Boolean,
) {
    var hasPassphrase by mutableStateOf(secrets?.hasPassphrase() == true)
        private set
    var settingPassphrase by mutableStateOf(false)
        private set
    var confirmingOff by mutableStateOf(false)
        private set
    private var afterSet: (() -> Unit)? = null

    val available: Boolean get() = secrets != null
    val on: Boolean get() = hasPassphrase || budgetEncrypted

    /** Whether a backup can be made right now, or needs a passphrase set first. */
    val ready: Boolean get() = !budgetEncrypted || hasPassphrase

    /** The passphrase to seal a backup with, or null while encryption is off; throws when it's on but can't be read. */
    fun passphrase(): String? = if (hasPassphrase) checkNotNull(secrets?.passphrase?.read()) else null

    fun askForPassphrase(then: (() -> Unit)? = null) {
        afterSet = then
        settingPassphrase = true
    }

    fun closePassphrase(passphrase: String?) {
        settingPassphrase = false
        val next = afterSet
        afterSet = null
        if (passphrase != null && secrets?.setPassphrase(passphrase) == true) {
            hasPassphrase = true
            next?.invoke()
        }
    }

    fun turn(on: Boolean) {
        if (on) {
            askForPassphrase()
        } else if (!budgetEncrypted) {
            confirmingOff = true
        }
    }

    fun confirmOff(stop: Boolean) {
        confirmingOff = false
        if (stop && !budgetEncrypted && secrets?.setPassphrase(null) == true) hasPassphrase = false
    }
}

@Composable
internal fun rememberBackupEncryption(
    secrets: BackupSecrets?,
    budgetEncrypted: Boolean,
): BackupEncryption = remember(secrets, budgetEncrypted) { BackupEncryption(secrets, budgetEncrypted) }

/** The encrypt switch, and the passphrase row while it's on. */
@Composable
internal fun BackupEncryptionSection(encryption: BackupEncryption) {
    SectionCard(stringResource(Res.string.backup_encryption_section)) {
        ToggleRow(
            stringResource(Res.string.backup_encrypt),
            stringResource(
                when {
                    encryption.budgetEncrypted -> Res.string.backup_encrypt_always_on
                    !encryption.available -> Res.string.backup_encrypt_unavailable
                    encryption.on -> Res.string.backup_encrypt_on
                    else -> Res.string.backup_encrypt_off
                },
            ),
            checked = encryption.on,
            enabled = encryption.available && !encryption.budgetEncrypted,
            leadingIcon = Lucide.Lock,
        ) { encryption.turn(it) }
        if (encryption.on && encryption.available) {
            DividerLine()
            ListRow(
                stringResource(if (encryption.hasPassphrase) Res.string.backup_change_passphrase else Res.string.backup_set_passphrase),
                if (encryption.hasPassphrase) null else stringResource(Res.string.backup_set_passphrase_detail),
                leading = RowLeading.Icon(Lucide.KeyRound),
                onClick = { encryption.askForPassphrase() },
            )
        }
    }
    PassphraseSetupDialog(
        encryption.settingPassphrase,
        changing = encryption.hasPassphrase,
        reason =
            if (encryption.budgetEncrypted && !encryption.hasPassphrase) {
                stringResource(Res.string.backup_encrypted_budget_reason)
            } else {
                null
            },
        onClose = encryption::closePassphrase,
    )
    if (encryption.confirmingOff) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.backup_stop_encrypting_title),
            message = stringResource(Res.string.backup_stop_encrypting_message),
            confirmLabel = stringResource(Res.string.backup_stop_encrypting),
            dismissLabel = stringResource(Res.string.backup_stop_encrypting_keep),
            onDismissRequest = { encryption.confirmOff(false) },
            onConfirm = { encryption.confirmOff(true) },
        )
    }
}

/** Sets or changes the backup passphrase; it isn't shown again and Tandem can't recover it. */
@Composable
internal fun PassphraseSetupDialog(
    visible: Boolean,
    changing: Boolean,
    reason: String?,
    onClose: (String?) -> Unit,
) {
    var passphrase by remember(visible) { mutableStateOf("") }
    var confirmation by remember(visible) { mutableStateOf("") }
    val ready = passphrase.length >= MIN_PASSPHRASE && confirmation == passphrase
    TandemChoiceDialog(visible = visible, onDismissRequest = { onClose(null) }) {
        SheetCard(
            header = {
                TandemModalHeader(
                    stringResource(if (changing) Res.string.backup_change_passphrase else Res.string.backup_encrypt),
                    onClose = { onClose(null) },
                    leadingIcon = Lucide.KeyRound,
                )
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.tap_to_pay_save),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = ready,
                ) { onClose(passphrase) }
            },
        ) {
            reason?.let { BodyText(it) }
            BodyText(stringResource(Res.string.backup_passphrase_intro))
            TextFieldCard(stringResource(Res.string.backup_passphrase), passphrase, { passphrase = it }, TextFieldOptions(isSecret = true))
            TextFieldCard(
                stringResource(Res.string.backup_passphrase_confirm),
                confirmation,
                { confirmation = it },
                TextFieldOptions(isSecret = true, onSubmit = { if (ready) onClose(passphrase) }),
            )
            FieldErrorMessage(
                when {
                    confirmation.isNotEmpty() && confirmation != passphrase -> {
                        stringResource(Res.string.backup_passphrase_mismatch)
                    }

                    passphrase.isNotEmpty() && passphrase.length < MIN_PASSPHRASE -> {
                        pluralStringResource(Res.plurals.backup_passphrase_too_short, MIN_PASSPHRASE, MIN_PASSPHRASE)
                    }

                    else -> {
                        null
                    }
                },
            )
        }
    }
}
