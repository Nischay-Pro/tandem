@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.ui.core.BUDGET_PASSWORD_INCORRECT_ERROR_CODE
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.elapsedMillisSinceBoot
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalBackgroundBudgetKeyStore
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.dropUnlock
import app.tandemforactual.ui.core.session.sealedWaitingCount
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.UnlockWait
import app.tandemforactual.ui.core.ui.BiometricPasswordCheckbox
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auth_budget_encrypted_enter_password
import app.tandemforactual.ui.generated.resources.auth_other_password_needed
import app.tandemforactual.ui.generated.resources.auth_other_password_needed_plans
import app.tandemforactual.ui.generated.resources.auth_other_password_needed_saved
import app.tandemforactual.ui.generated.resources.auth_prompt_speed_up_unlocking
import app.tandemforactual.ui.generated.resources.auth_prompt_unlock_budget
import app.tandemforactual.ui.generated.resources.auth_prompt_use_biometrics_for
import app.tandemforactual.ui.generated.resources.auth_try_again_in_seconds
import app.tandemforactual.ui.generated.resources.auth_unlock
import app.tandemforactual.ui.generated.resources.auth_unlocking
import app.tandemforactual.ui.generated.resources.auth_use_biometrics_instead
import app.tandemforactual.ui.generated.resources.auth_use_password_instead
import app.tandemforactual.ui.generated.resources.lock_budget_use_biometrics
import app.tandemforactual.ui.generated.resources.lock_unlock_with_button
import app.tandemforactual.ui.generated.resources.session_api_budget_key_unsupported
import app.tandemforactual.ui.generated.resources.session_sync_recovery_choose_budget
import app.tandemforactual.ui.generated.resources.setup_budget_encryption_password
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.setup_password
import app.tandemforactual.ui.generated.resources.setup_unlock_your_budget
import app.tandemforactual.ui.generated.resources.unlock_budget_password_rejected
import com.composables.icons.lucide.FingerprintPattern
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun EncryptedBudgetUnlock(
    state: AppState,
    mobileSession: TandemMobileSession,
    authenticator: DeviceAuthenticator?,
    vault: EncryptedBudgetVault?,
    lockState: AppLockState,
    appInForeground: Boolean,
    onChooseBudget: () -> Unit,
    onUnlocked: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val budgetId = state.selectedBudgetId
    val secretId = budgetPasswordSecretId(budgetId)
    val canUseBiometrics = remember(authenticator) { authenticator?.canStoreSecrets() == true }
    val biometric = biometricName(authenticator)
    val prompts = unlockPromptTitles(state.selectedBudget)
    val form =
        remember(budgetId) {
            val hasStoredPassword = canUseBiometrics && authenticator?.hasStoredSecret(secretId) == true
            unlockForm(hasStoredPassword, budgetId in state.biometricBudgetIds, mobileSession.budgetPasswordRejection)
        }
    val progress = remember { EncryptedBudgetUnlockProgress() }
    val waitSeconds = rememberUnlockWaitSeconds(state)
    val unlocker =
        EncryptedBudgetUnlocker(
            state,
            mobileSession,
            authenticator,
            vault,
            lockState,
            onUnlocked,
            form,
            progress,
            scope,
            canUseBiometrics,
            prompts,
            LocalBackgroundBudgetKeyStore.current,
        )
    DropUnlockAtLock(mobileSession, budgetId, lockState, form, progress)
    val waiting by produceState(0, budgetId, form.provenPassword) { value = mobileSession.sealedWaitingCount(budgetId) }
    LaunchedEffect(budgetId, appInForeground) {
        if (form.hasStoredPassword && !form.usePassword && appInForeground) unlocker.unlockWithBiometrics()
    }

    LockScaffold(
        if (form.usePassword) Lucide.LockKeyhole else Lucide.FingerprintPattern,
        stringResource(Res.string.setup_unlock_your_budget),
        unlockDetail(form, state.selectedBudget, biometric, waiting),
        rejections = form.rejections,
    ) {
        if (form.provenPassword != null && vault != null) {
            val replaced =
                ReplacedVaultUnlocker(state, mobileSession, authenticator, vault, lockState, form, progress, scope, prompts.unlock) {
                    unlocker.rememberChoice(it, fromBiometrics = false)
                }
            ReplacedVaultForm(form, progress.checking, waitSeconds, state.selectedBudget, waiting, replaced)
        } else if (form.usePassword) {
            PasswordUnlockForm(form, progress.checking, canUseBiometrics, waitSeconds) {
                unlocker.submit(form.password, fromBiometrics = false)
            }
        } else {
            BiometricUnlockForm(form, progress.checking, waitSeconds, biometric, onUnlock = unlocker::unlockWithBiometrics)
        }
        LeaveUnlock(progress, onChooseBudget)
    }
}

/**
 * Forgets what's typed, and what an earlier check opened, each time the lock is set. A check still running drops its own
 * result.
 */
@Composable
internal fun DropUnlockAtLock(
    mobileSession: TandemMobileSession,
    budgetId: String,
    lockState: AppLockState,
    form: EncryptedBudgetUnlockForm,
    progress: EncryptedBudgetUnlockProgress,
) {
    LaunchedEffect(lockState.timeoutLocks) {
        form.password = ""
        form.provenPassword = null
        if (!progress.checking && mobileSession.boundEncryptedBudgetId == budgetId) mobileSession.dropUnlock(budgetId)
    }
}

/** What the unlock screen asks for now. */
@Composable
private fun unlockDetail(
    form: EncryptedBudgetUnlockForm,
    budgetName: String,
    biometric: String,
    waiting: Int,
): String =
    when {
        form.provenPassword == null && form.usePassword -> {
            stringResource(Res.string.auth_budget_encrypted_enter_password, budgetName)
        }

        form.provenPassword == null -> {
            stringResource(Res.string.lock_budget_use_biometrics, budgetName, biometric)
        }

        waiting > 0 -> {
            pluralStringResource(Res.plurals.auth_other_password_needed_saved, waiting, budgetName, waiting)
        }

        form.vaultHasUnsentEdits -> {
            stringResource(Res.string.auth_other_password_needed, budgetName)
        }

        else -> {
            stringResource(Res.string.auth_other_password_needed_plans, budgetName)
        }
    }

/** Other ways on, with **Cancel** once an unlock takes unusually long, as a budget key made to be slow can. */
@Composable
private fun LeaveUnlock(
    progress: EncryptedBudgetUnlockProgress,
    onChooseBudget: () -> Unit,
) {
    val checking = progress.checking
    var slow by remember(checking) { mutableStateOf(false) }
    LaunchedEffect(checking) {
        if (checking) {
            delay(SLOW_UNLOCK_MILLIS)
            slow = true
        }
    }
    if (slow) LockTextAction(stringResource(Res.string.setup_cancel), onClick = progress::cancel)
    LockTextAction(stringResource(Res.string.session_sync_recovery_choose_budget)) {
        progress.cancel()
        onChooseBudget()
    }
}

/** The seconds left of the wait after wrong passwords, counted down once a second. A wait that's over is dropped. */
@Composable
internal fun rememberUnlockWaitSeconds(
    state: AppState,
    elapsedMillis: () -> Long = ::elapsedMillisSinceBoot,
): Long {
    var now by remember { mutableStateOf(elapsedMillis()) }
    LaunchedEffect(state.unlockWait) {
        val wait = state.unlockWait.afterRestart(elapsedMillis())
        state.unlockWait = wait
        now = elapsedMillis()
        while (wait.left(now) > 0L) {
            delay(MILLIS_PER_SECOND)
            now = elapsedMillis()
        }
        state.unlockWait = UnlockWait()
    }
    return (state.unlockWait.left(now) + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
}

/** Password field, biometrics opt-in and unlock button. */
@Composable
private fun PasswordUnlockForm(
    form: EncryptedBudgetUnlockForm,
    checking: Boolean,
    canUseBiometrics: Boolean,
    waitSeconds: Long,
    onSubmit: () -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.setup_budget_encryption_password),
        form.password,
        {
            form.password = it
            form.error = null
        },
        TextFieldOptions(
            placeholder = stringResource(Res.string.setup_password),
            isSecret = true,
            onSubmit = { if (form.password.isNotBlank() && !checking && waitSeconds == 0L) onSubmit() },
        ),
    )
    FieldErrorMessage(form.error?.resolve())
    if (canUseBiometrics) {
        BiometricPasswordCheckbox(form.rememberWithBiometrics) { form.rememberWithBiometrics = it }
    }
    TandemActionButton(
        when {
            checking -> stringResource(Res.string.auth_unlocking)
            waitSeconds > 0 -> stringResource(Res.string.auth_try_again_in_seconds, waitSeconds)
            else -> stringResource(Res.string.auth_unlock)
        },
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = form.password.isNotBlank() && !checking && waitSeconds == 0L,
        loading = checking,
    ) { onSubmit() }
    if (form.hasStoredPassword) LockTextAction(stringResource(Res.string.auth_use_biometrics_instead)) { form.usePassword = false }
}

/** Biometric unlock button with a way back to the password. */
@Composable
private fun BiometricUnlockForm(
    form: EncryptedBudgetUnlockForm,
    checking: Boolean,
    waitSeconds: Long,
    biometricName: String,
    onUnlock: () -> Unit,
) {
    FieldErrorMessage(form.error?.resolve())
    TandemActionButton(
        when {
            checking -> stringResource(Res.string.auth_unlocking)
            waitSeconds > 0 -> stringResource(Res.string.auth_try_again_in_seconds, waitSeconds)
            else -> stringResource(Res.string.lock_unlock_with_button, biometricName)
        },
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = !checking && waitSeconds == 0L,
        loading = checking,
        onClick = onUnlock,
    )
    LockTextAction(stringResource(Res.string.auth_use_password_instead)) { form.usePassword = true }
}

@Composable
private fun unlockPromptTitles(budgetName: String): UnlockPromptTitles =
    UnlockPromptTitles(
        unlock = stringResource(Res.string.auth_prompt_unlock_budget, budgetName),
        speedUp = stringResource(Res.string.auth_prompt_speed_up_unlocking, budgetName),
        remember = stringResource(Res.string.auth_prompt_use_biometrics_for, budgetName),
    )

private fun unlockForm(
    hasStoredPassword: Boolean,
    choseBiometrics: Boolean,
    passwordRejection: String?,
): EncryptedBudgetUnlockForm =
    EncryptedBudgetUnlockForm(
        hasStoredPassword = hasStoredPassword,
        rememberWithBiometrics = hasStoredPassword || choseBiometrics,
        error =
            when (passwordRejection) {
                BUDGET_PASSWORD_INCORRECT_ERROR_CODE -> uiText(Res.string.unlock_budget_password_rejected)
                BUDGET_KEY_UNSUPPORTED_ERROR -> uiText(Res.string.session_api_budget_key_unsupported)
                else -> null
            },
    )

private const val SLOW_UNLOCK_MILLIS = 3L * MILLIS_PER_SECOND
