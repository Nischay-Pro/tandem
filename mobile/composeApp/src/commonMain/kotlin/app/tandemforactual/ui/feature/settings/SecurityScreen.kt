@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.security.AppLockDelay
import app.tandemforactual.ui.core.security.BiometricKind
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.security.failureMessage
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.pendingEditCount
import app.tandemforactual.ui.core.session.readOnlyConfirmationLines
import app.tandemforactual.ui.core.session.unlockSecret
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.LabelText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.AnimatedErrorMessage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.lock_unlock_with_button
import app.tandemforactual.ui.generated.resources.read_only_confirm_intro
import app.tandemforactual.ui.generated.resources.read_only_confirm_title
import app.tandemforactual.ui.generated.resources.read_only_confirm_turn_on
import app.tandemforactual.ui.generated.resources.security_app_access
import app.tandemforactual.ui.generated.resources.security_biometric_encrypted_detail
import app.tandemforactual.ui.generated.resources.security_biometric_needs_screen_lock
import app.tandemforactual.ui.generated.resources.security_biometric_needs_strong
import app.tandemforactual.ui.generated.resources.security_biometric_turn_off
import app.tandemforactual.ui.generated.resources.security_biometric_turn_off_detail
import app.tandemforactual.ui.generated.resources.security_biometric_turn_on
import app.tandemforactual.ui.generated.resources.security_biometric_unavailable
import app.tandemforactual.ui.generated.resources.security_biometric_unlock
import app.tandemforactual.ui.generated.resources.security_biometric_unlock_budget_first
import app.tandemforactual.ui.generated.resources.security_cancel
import app.tandemforactual.ui.generated.resources.security_encrypted_budget
import app.tandemforactual.ui.generated.resources.security_encrypted_budget_locked
import app.tandemforactual.ui.generated.resources.security_encrypted_budget_locked_detail
import app.tandemforactual.ui.generated.resources.security_encrypted_budget_not_used
import app.tandemforactual.ui.generated.resources.security_encrypted_budget_unlocked
import app.tandemforactual.ui.generated.resources.security_encrypted_budget_unlocked_detail
import app.tandemforactual.ui.generated.resources.security_hide_amounts
import app.tandemforactual.ui.generated.resources.security_hide_amounts_detail
import app.tandemforactual.ui.generated.resources.security_hide_names
import app.tandemforactual.ui.generated.resources.security_hide_names_detail
import app.tandemforactual.ui.generated.resources.security_lock_after
import app.tandemforactual.ui.generated.resources.security_lock_editing
import app.tandemforactual.ui.generated.resources.security_lock_editing_actual_unsupported
import app.tandemforactual.ui.generated.resources.security_lock_editing_detail
import app.tandemforactual.ui.generated.resources.security_privacy
import app.tandemforactual.ui.generated.resources.security_shake_to_hide
import app.tandemforactual.ui.generated.resources.security_shake_to_hide_detail
import app.tandemforactual.ui.generated.resources.security_two_finger_tap
import app.tandemforactual.ui.generated.resources.security_two_finger_tap_detail
import com.composables.icons.lucide.CaseSensitive
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PencilOff
import com.composables.icons.lucide.Pointer
import com.composables.icons.lucide.ScanFace
import com.composables.icons.lucide.Vibrate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SecurityScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val pendingWrites = mobileSession.pendingEditCount(state.selectedBudgetId)
    val hasBankLinks = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId).isNotEmpty()
    PageColumn {
        AppAccessSection(state, pendingWrites, hasBankLinks)
        SectionCard(stringResource(Res.string.security_privacy)) {
            ToggleRow(
                title = stringResource(Res.string.security_hide_amounts),
                subtitle = stringResource(Res.string.security_hide_amounts_detail),
                checked = state.privacyModeEnabled,
                leadingIcon = Lucide.EyeOff,
                onChange = { state.privacyModeEnabled = it },
            )
            DividerLine()
            ToggleRow(
                title = stringResource(Res.string.security_hide_names),
                subtitle = stringResource(Res.string.security_hide_names_detail),
                checked = state.privacyMaskNames,
                enabled = state.privacyModeEnabled,
                leadingIcon = Lucide.CaseSensitive,
                onChange = { state.privacyMaskNames = it },
            )
            DividerLine()
            ToggleRow(
                title = stringResource(Res.string.security_two_finger_tap),
                subtitle = stringResource(Res.string.security_two_finger_tap_detail),
                checked = state.hideAmountsGesture,
                leadingIcon = Lucide.Pointer,
                onChange = { state.hideAmountsGesture = it },
            )
            DividerLine()
            ToggleRow(
                title = stringResource(Res.string.security_shake_to_hide),
                subtitle = stringResource(Res.string.security_shake_to_hide_detail),
                checked = state.hideAmountsShake,
                leadingIcon = Lucide.Vibrate,
                onChange = { state.hideAmountsShake = it },
            )
        }
        AnimatedErrorMessage(mobileSession.credentialStorageError?.resolve())
    }
}

/** Biometric unlock, how soon it locks again, and the editing lock, which asks first because of what it holds back. */
@Composable
private fun AppAccessSection(
    state: AppState,
    pendingWrites: Int,
    hasBankLinks: Boolean,
) {
    var confirmReadOnly by remember { mutableStateOf(false) }
    SectionCard(stringResource(Res.string.security_app_access)) {
        BiometricUnlockToggle(state)
        AnimatedReveal(visible = state.biometricLockEnabled) {
            Column {
                DividerLine()
                LockAfterChoice(state.appLockDelay) { state.appLockDelay = it }
            }
        }
        DividerLine()
        ToggleRow(
            title = stringResource(Res.string.security_lock_editing),
            subtitle =
                stringResource(
                    when {
                        state.actualUnsupported -> Res.string.security_lock_editing_actual_unsupported
                        else -> Res.string.security_lock_editing_detail
                    },
                ),
            checked = state.lockEditing,
            leadingIcon = Lucide.PencilOff,
            onChange = { on -> if (on) confirmReadOnly = true else state.lockEditing = false },
        )
        DividerLine()
        EncryptedBudgetRow(state)
    }
    if (confirmReadOnly) {
        ReadOnlyConfirmation(
            lines = readOnlyConfirmationLines(pendingWrites, hasBankLinks),
            onDismiss = { confirmReadOnly = false },
        ) {
            confirmReadOnly = false
            state.lockEditing = true
        }
    }
}

/** Says what read-only will hold back before it is turned on. */
@Composable
private fun ReadOnlyConfirmation(
    lines: List<UiText>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.read_only_confirm_title),
        message = stringResource(Res.string.read_only_confirm_intro),
        confirmLabel = stringResource(Res.string.read_only_confirm_turn_on),
        dismissLabel = stringResource(Res.string.security_cancel),
        content = { lines.forEach { BodyText(it.resolve()) } },
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

/** Whether the open budget is encrypted in Actual, and whether it is unlocked on this device. */
@Composable
private fun EncryptedBudgetRow(state: AppState) {
    ListRow(
        stringResource(Res.string.security_encrypted_budget),
        when {
            !state.selectedBudgetEncrypted -> stringResource(Res.string.security_encrypted_budget_not_used)
            state.encryptedPassword.isNotBlank() -> stringResource(Res.string.security_encrypted_budget_unlocked_detail)
            else -> stringResource(Res.string.security_encrypted_budget_locked_detail)
        },
        when {
            !state.selectedBudgetEncrypted -> null
            state.encryptedPassword.isNotBlank() -> stringResource(Res.string.security_encrypted_budget_unlocked)
            else -> stringResource(Res.string.security_encrypted_budget_locked)
        },
        leading = RowLeading.Icon(Lucide.LockKeyhole),
        options =
            ListRowOptions(
                showChevron = false,
                trailingColor = if (state.encryptedPassword.isNotBlank()) tandemPalette.positive else tandemPalette.warning,
            ),
    )
}

/** How long Tandem can stay in the background before it asks for the device lock again. */
@Composable
private fun LockAfterChoice(
    selected: AppLockDelay,
    onSelect: (AppLockDelay) -> Unit,
) {
    val choices = AppLockDelay.entries
    SectionCardBody {
        LabelText(stringResource(Res.string.security_lock_after))
        SegmentedSelector(choices.map { stringResource(it.label) to (it == selected) }) { onSelect(choices[it]) }
    }
}

/** Turns biometric unlock on or off, confirming with the device first and saying why a check failed. */
@Composable
private fun BiometricUnlockToggle(state: AppState) {
    val authenticator = LocalDeviceAuthenticator.current
    val vault = LocalEncryptedBudgetVault.current
    val biometricAvailable = remember(authenticator) { authenticator?.isAvailable() == true }
    val canStoreSecrets = remember(authenticator) { authenticator?.canStoreSecrets() == true }
    val biometricName = stringResource(remember(authenticator) { authenticator?.biometricKind() ?: BiometricKind.ANY }.label)
    var failure by remember { mutableStateOf<StringResource?>(null) }
    val turnOnTitle = stringResource(Res.string.security_biometric_turn_on)
    val turnOffTitle = stringResource(Res.string.security_biometric_turn_off)
    val canEnable =
        canEnableBiometricUnlock(
            encryptedBudget = state.selectedBudgetEncrypted,
            hasEncryptionPassword = state.encryptedPassword.isNotBlank(),
            canStoreSecrets = canStoreSecrets,
            deviceAuthenticationAvailable = biometricAvailable,
        )
    val confirm: (String, () -> Unit) -> Unit = { title, onConfirmed ->
        failure = null
        authenticator?.authenticate(title) { result ->
            if (result == DeviceAuthResult.SUCCESS) onConfirmed() else failure = result.failureMessage()
        }
    }
    ToggleRow(
        title = stringResource(Res.string.security_biometric_unlock),
        subtitle = biometricUnlockSubtitle(state, authenticator != null, biometricAvailable, canStoreSecrets, biometricName),
        checked = state.biometricLockEnabled,
        enabled = canEnable || state.biometricLockEnabled,
        leadingIcon = Lucide.ScanFace,
        onChange = { enable ->
            when {
                authenticator == null -> {
                    if (!enable) state.biometricLockEnabled = false
                }

                !enable -> {
                    confirm(turnOffTitle) {
                        authenticator.deleteAllSecrets()
                        state.biometricLockEnabled = false
                    }
                }

                !canEnable -> {
                }

                state.selectedBudgetEncrypted -> {
                    authenticator.storeSecret(
                        budgetPasswordSecretId(state.selectedBudgetId),
                        unlockSecret(vault, state.selectedBudgetId, state.encryptedPassword),
                        turnOnTitle,
                    ) { stored ->
                        if (stored) state.biometricLockEnabled = true
                    }
                }

                else -> {
                    confirm(turnOnTitle) { state.biometricLockEnabled = true }
                }
            }
        },
    )
    FieldErrorMessage(failure?.let { stringResource(it) })
}

@Composable
private fun biometricUnlockSubtitle(
    state: AppState,
    hasAuthenticator: Boolean,
    biometricAvailable: Boolean,
    canStoreSecrets: Boolean,
    biometricName: String,
): String =
    when {
        !hasAuthenticator -> {
            stringResource(Res.string.security_biometric_unavailable)
        }

        state.biometricLockEnabled -> {
            stringResource(Res.string.security_biometric_turn_off_detail)
        }

        state.selectedBudgetEncrypted && state.encryptedPassword.isBlank() -> {
            stringResource(Res.string.security_biometric_unlock_budget_first)
        }

        state.selectedBudgetEncrypted && !canStoreSecrets -> {
            stringResource(Res.string.security_biometric_needs_strong)
        }

        !biometricAvailable -> {
            stringResource(Res.string.security_biometric_needs_screen_lock)
        }

        state.selectedBudgetEncrypted -> {
            stringResource(Res.string.security_biometric_encrypted_detail)
        }

        else -> {
            stringResource(Res.string.lock_unlock_with_button, biometricName)
        }
    }
