@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.security.failureMessage
import app.tandemforactual.ui.core.session.unlockSecret
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.chooseBiometrics
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auth_prompt_use_biometrics_for
import app.tandemforactual.ui.generated.resources.biometric_unlock_budget
import app.tandemforactual.ui.generated.resources.biometric_unlock_budget_detail
import app.tandemforactual.ui.generated.resources.budget_locked_save_failed
import app.tandemforactual.ui.generated.resources.security_biometric_app_detail
import app.tandemforactual.ui.generated.resources.security_biometric_app_detail_encrypted
import app.tandemforactual.ui.generated.resources.security_biometric_needs_screen_lock
import app.tandemforactual.ui.generated.resources.security_biometric_needs_strong
import app.tandemforactual.ui.generated.resources.security_biometric_turn_off
import app.tandemforactual.ui.generated.resources.security_biometric_turn_on
import app.tandemforactual.ui.generated.resources.security_biometric_unavailable
import app.tandemforactual.ui.generated.resources.security_biometric_unlock
import app.tandemforactual.ui.generated.resources.security_biometric_unlock_budget_first
import app.tandemforactual.ui.generated.resources.security_budget_biometrics_saved
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ScanFace
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Locks the whole app, after a check with the device. Budget passwords saved behind biometrics stay as they are. */
@Composable
internal fun AppLockToggle(
    state: AppState,
    onTurnedOn: () -> Unit,
) {
    val authenticator = LocalDeviceAuthenticator.current
    val available = remember(authenticator) { authenticator?.isAvailable() == true }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    val turnOnTitle = stringResource(Res.string.security_biometric_turn_on)
    val turnOffTitle = stringResource(Res.string.security_biometric_turn_off)
    val subtitle =
        when {
            authenticator == null -> Res.string.security_biometric_unavailable
            !available -> Res.string.security_biometric_needs_screen_lock
            state.selectedBudgetEncrypted -> Res.string.security_biometric_app_detail_encrypted
            else -> Res.string.security_biometric_app_detail
        }
    ToggleRow(
        title = stringResource(Res.string.security_biometric_unlock),
        subtitle = stringResource(subtitle),
        checked = state.biometricLockEnabled,
        enabled = available || state.biometricLockEnabled,
        leadingIcon = Lucide.ScanFace,
        onChange = { enable ->
            failure = null
            if (authenticator == null) {
                if (!enable) state.biometricLockEnabled = false
            } else {
                authenticator.authenticate(if (enable) turnOnTitle else turnOffTitle) { result ->
                    if (result == DeviceAuthResult.SUCCESS) {
                        state.biometricLockEnabled = enable
                        if (enable) onTurnedOn()
                    } else {
                        failure = result.failureMessage()
                    }
                }
            }
        },
    )
    FieldErrorMessage(failure?.let { stringResource(it) })
}

/** Keeps the open encrypted budget's password behind biometrics, for that budget only, or removes it. */
@Composable
internal fun BudgetBiometricsToggle(state: AppState) {
    val authenticator = LocalDeviceAuthenticator.current
    val vault = LocalEncryptedBudgetVault.current
    val budgetId = state.selectedBudgetId
    val secretId = budgetPasswordSecretId(budgetId)
    val canStore = remember(authenticator) { authenticator?.canStoreSecrets() == true }
    var saved by remember(authenticator, secretId) { mutableStateOf(authenticator?.hasStoredSecret(secretId) == true) }
    var failure by remember(secretId) { mutableStateOf<StringResource?>(null) }
    val prompt = stringResource(Res.string.auth_prompt_use_biometrics_for, state.selectedBudget)
    val subtitle =
        when {
            authenticator == null -> Res.string.security_biometric_unavailable
            saved -> Res.string.security_budget_biometrics_saved
            !canStore -> Res.string.security_biometric_needs_strong
            state.encryptedPassword.isBlank() -> Res.string.security_biometric_unlock_budget_first
            else -> Res.string.biometric_unlock_budget_detail
        }
    ToggleRow(
        title = stringResource(Res.string.biometric_unlock_budget),
        subtitle = stringResource(subtitle),
        checked = saved,
        enabled = saved || (canStore && state.encryptedPassword.isNotBlank()),
        leadingIcon = Lucide.KeyRound,
        onChange = { enable ->
            failure = null
            if (enable) {
                authenticator?.storeSecret(secretId, unlockSecret(vault, budgetId, state.encryptedPassword), prompt) { result ->
                    if (result == DeviceAuthResult.SUCCESS) {
                        saved = true
                        state.chooseBiometrics(budgetId, on = true)
                    }
                    failure = result.saveFailureMessage()
                }
            } else {
                authenticator?.deleteSecret(secretId)
                saved = false
                state.chooseBiometrics(budgetId, on = false)
            }
        },
    )
    FieldErrorMessage(failure?.let { stringResource(it) })
}

/** Why the password couldn't be saved behind biometrics, or null when it was saved or the prompt was dismissed. */
private fun DeviceAuthResult.saveFailureMessage(): StringResource? =
    if (this == DeviceAuthResult.UNAVAILABLE) Res.string.budget_locked_save_failed else failureMessage()
