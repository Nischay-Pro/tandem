@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.security.AppLockDelay
import app.tandemforactual.ui.core.security.BiometricKind
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.security.failureMessage
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.unlockSecret
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.unsentWrites
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.LabelText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.AnimatedPreviewNote
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.lock_unlock_with_button
import app.tandemforactual.ui.generated.resources.security_lock_after
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SecurityScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val hasPendingWrites = mobileSession.pendingWrites.unsentWrites().isNotEmpty()
    val canChangeReadOnly = state.readOnlyMode || !hasPendingWrites
    PageColumn {
        AppAccessSection(state, hasPendingWrites, canChangeReadOnly)
        SectionCard("Privacy") {
            ToggleRow(
                title = "Hide budget amounts",
                subtitle = "Tap an amount to show it briefly",
                checked = state.privacyModeEnabled,
                onChange = { state.privacyModeEnabled = it },
            )
            DividerLine()
            ToggleRow(
                title = "Two-finger double tap",
                subtitle = "Turns Hide budget amounts on or off from any screen",
                checked = state.hideAmountsGesture,
                onChange = { state.hideAmountsGesture = it },
            )
            DividerLine()
            ToggleRow(
                title = "Shake to hide amounts",
                subtitle = "Shake the phone to turn Hide budget amounts on or off",
                checked = state.hideAmountsShake,
                onChange = { state.hideAmountsShake = it },
            )
            DividerLine()
            ToggleRow(
                title = "Hide names too",
                subtitle = "Hide budget amounts also masks account, category and payee names, for sharing your screen",
                checked = state.privacyMaskNames,
                onChange = { state.privacyMaskNames = it },
            )
            DividerLine()
            ListRow(
                "Encrypted budget",
                when {
                    !state.selectedBudgetEncrypted -> "Not used by this budget"
                    state.encryptedPassword.isNotBlank() -> "Unlocked for this session"
                    else -> "Enter the password to open it"
                },
                when {
                    !state.selectedBudgetEncrypted -> null
                    state.encryptedPassword.isNotBlank() -> "Unlocked"
                    else -> "Locked"
                },
                leading = RowLeading.None,
                options =
                    ListRowOptions(
                        showChevron = false,
                        subtitleMaxLines = 1,
                        trailingColor = if (state.encryptedPassword.isNotBlank()) tandemPalette.positive else tandemPalette.warning,
                    ),
            )
        }
        AnimatedPreviewNote(mobileSession.credentialStorageError?.resolve())
    }
}

/** Biometric unlock, how soon it locks again, and the editing lock. */
@Composable
private fun AppAccessSection(
    state: AppState,
    hasPendingWrites: Boolean,
    canChangeReadOnly: Boolean,
) {
    SectionCard("App access") {
        BiometricUnlockToggle(state)
        AnimatedReveal(visible = state.biometricLockEnabled) {
            Column {
                DividerLine()
                LockAfterChoice(state.appLockDelay) { state.appLockDelay = it }
            }
        }
        DividerLine()
        ToggleRow(
            title = "Lock editing",
            subtitle =
                if (hasPendingWrites && !state.readOnlyMode) "Sync pending edits first" else "Blocks budget changes on this device",
            checked = state.readOnlyMode,
            enabled = canChangeReadOnly,
            onChange = { state.readOnlyMode = it },
        )
    }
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
        title = "Biometric unlock",
        subtitle = biometricUnlockSubtitle(state, authenticator != null, biometricAvailable, canStoreSecrets, biometricName),
        checked = state.biometricLockEnabled,
        enabled = canEnable || state.biometricLockEnabled,
        onChange = { enable ->
            when {
                authenticator == null -> {
                    if (!enable) state.biometricLockEnabled = false
                }

                !enable -> {
                    confirm("Turn off biometric unlock") {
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
                        "Turn on biometric unlock",
                    ) { stored ->
                        if (stored) state.biometricLockEnabled = true
                    }
                }

                else -> {
                    confirm("Turn on biometric unlock") { state.biometricLockEnabled = true }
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
        !hasAuthenticator -> "Not available on this device"
        state.biometricLockEnabled -> "Turning this off removes all saved budget passwords on this device"
        state.selectedBudgetEncrypted && state.encryptedPassword.isBlank() -> "Unlock this budget before setting up biometric unlock"
        state.selectedBudgetEncrypted && !canStoreSecrets -> "Set up fingerprint or secure face unlock on this device first"
        !biometricAvailable -> "Set up a screen lock on this device first"
        state.selectedBudgetEncrypted -> "Unlock your encrypted budget with biometrics"
        else -> stringResource(Res.string.lock_unlock_with_button, biometricName)
    }
