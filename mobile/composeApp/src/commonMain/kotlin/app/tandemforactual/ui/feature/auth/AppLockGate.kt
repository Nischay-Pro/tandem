@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.auth
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.BUDGET_PASSWORD_INCORRECT_ERROR_CODE
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.security.BiometricKind
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalBackgroundBudgetKeyStore
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.security.failureMessage
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.BiometricPasswordCheckbox
import app.tandemforactual.ui.core.ui.SyncStatusRing
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.PrimaryButton
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.shakeOnReject
import app.tandemforactual.ui.design.templates.DisplayHeadline
import app.tandemforactual.ui.design.templates.HeadlineDetail
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auth_budget_encrypted_enter_password
import app.tandemforactual.ui.generated.resources.auth_prompt_speed_up_unlocking
import app.tandemforactual.ui.generated.resources.auth_prompt_unlock_budget
import app.tandemforactual.ui.generated.resources.auth_prompt_use_biometrics_for
import app.tandemforactual.ui.generated.resources.auth_tandem_locked
import app.tandemforactual.ui.generated.resources.auth_try_again_in_seconds
import app.tandemforactual.ui.generated.resources.auth_unlock
import app.tandemforactual.ui.generated.resources.auth_unlock_tandem
import app.tandemforactual.ui.generated.resources.auth_unlocking
import app.tandemforactual.ui.generated.resources.auth_use_biometrics_instead
import app.tandemforactual.ui.generated.resources.auth_use_password_instead
import app.tandemforactual.ui.generated.resources.lock_budget_use_biometrics
import app.tandemforactual.ui.generated.resources.lock_unlock_with
import app.tandemforactual.ui.generated.resources.lock_unlock_with_button
import app.tandemforactual.ui.generated.resources.session_sync_recovery_choose_budget
import app.tandemforactual.ui.generated.resources.setup_budget_encryption_password
import app.tandemforactual.ui.generated.resources.setup_password
import app.tandemforactual.ui.generated.resources.setup_unlock_your_budget
import app.tandemforactual.ui.generated.resources.unlock_budget_password_rejected
import com.composables.icons.lucide.FingerprintPattern
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AppLockGate(
    state: AppState,
    mobileSession: TandemMobileSession,
    route: AppRoute,
    authenticator: DeviceAuthenticator?,
    lockState: AppLockState,
    appInForeground: Boolean,
    onChooseBudget: () -> Unit,
    vault: EncryptedBudgetVault? = null,
    onUnlocked: () -> Unit = {},
    backTargetRoute: AppRoute? = null,
    backProgress: Float = 0f,
) {
    ForgetBudgetPasswordWhenLocked(state, mobileSession, authenticator, lockState)
    val budgetLocked = needsEncryptedBudgetUnlock(state, route)
    val lockedBehindBack =
        !budgetLocked && backProgress > 0f && backTargetRoute != null && needsEncryptedBudgetUnlock(state, backTargetRoute)
    val appLocked = !budgetLocked && deviceLockShown(state, authenticator != null, lockState.unlocked)
    var prompting by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    var rejections by remember { mutableIntStateOf(0) }
    val promptTitle = stringResource(Res.string.auth_unlock_tandem)
    val unlockApp: () -> Unit = {
        if (authenticator != null && !prompting) {
            prompting = true
            failure = null
            authenticator.authenticate(promptTitle) { result ->
                prompting = false
                if (result == DeviceAuthResult.SUCCESS) lockState.unlock() else failure = result.failureMessage()
                if (result.rejectsUnlock()) rejections++
            }
        }
    }
    val biometricName = biometricName(authenticator)
    LaunchedEffect(appLocked, appInForeground) {
        if (appLocked && appInForeground) unlockApp()
    }
    AnimatedVisibility(appLocked, enter = EnterTransition.None, exit = fadeOut()) {
        LockScaffold(
            Lucide.LockKeyhole,
            stringResource(Res.string.auth_tandem_locked),
            stringResource(Res.string.lock_unlock_with, biometricName),
            rejections = rejections,
        ) {
            FieldErrorMessage(failure?.let { stringResource(it) })
            PrimaryButton(stringResource(Res.string.auth_unlock), onClick = unlockApp)
        }
    }
    AnimatedVisibility(budgetLocked || lockedBehindBack, enter = EnterTransition.None, exit = fadeOut()) {
        Box(Modifier.graphicsLayer { alpha = if (budgetLocked) 1f else backProgress }) {
            EncryptedBudgetUnlock(
                state,
                mobileSession,
                authenticator,
                vault,
                lockState,
                appInForeground && budgetLocked,
                onChooseBudget,
                onUnlocked,
            )
        }
    }
}

/** Clears the typed budget password whenever the app locks, and forgets a saved one the server rejected. */
@Composable
private fun ForgetBudgetPasswordWhenLocked(
    state: AppState,
    mobileSession: TandemMobileSession,
    authenticator: DeviceAuthenticator?,
    lockState: AppLockState,
) {
    LaunchedEffect(lockState.unlocked, state.selectedBudgetEncrypted) {
        if (!lockState.unlocked && state.selectedBudgetEncrypted) state.encryptedPassword = ""
    }
    LaunchedEffect(lockState) {
        snapshotFlow { lockState.timeoutLocks }.drop(1).collect {
            if (state.selectedBudgetEncrypted) state.encryptedPassword = ""
        }
    }
    LaunchedEffect(mobileSession.budgetPasswordRejection) {
        val rejection = mobileSession.budgetPasswordRejection
        if (rejection != null && state.selectedBudgetEncrypted) {
            state.encryptedPassword = ""
            if (rejection == BUDGET_PASSWORD_INCORRECT_ERROR_CODE) {
                val secretId = budgetPasswordSecretId(state.selectedBudgetId)
                authenticator?.deleteSecret(secretId)
                authenticator?.forgetPasswordCheck(secretId)
            }
        }
    }
}

@Composable
private fun EncryptedBudgetUnlock(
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
    val prompts =
        UnlockPromptTitles(
            unlock = stringResource(Res.string.auth_prompt_unlock_budget, state.selectedBudget),
            speedUp = stringResource(Res.string.auth_prompt_speed_up_unlocking, state.selectedBudget),
            remember = stringResource(Res.string.auth_prompt_use_biometrics_for, state.selectedBudget),
        )
    val form =
        remember(budgetId) {
            val hasStoredPassword = canUseBiometrics && authenticator?.hasStoredSecret(secretId) == true
            EncryptedBudgetUnlockForm(
                hasStoredPassword = hasStoredPassword,
                rememberWithBiometrics = hasStoredPassword || state.biometricLockEnabled,
                error =
                    when (mobileSession.budgetPasswordRejection) {
                        BUDGET_PASSWORD_INCORRECT_ERROR_CODE -> uiText(Res.string.unlock_budget_password_rejected)
                        else -> null
                    },
            )
        }
    val progress = remember { EncryptedBudgetUnlockProgress() }
    val retryAtMillis = state.unlockRetryAtEpochMillis
    val waitSeconds = rememberRetryWaitSeconds(mobileSession, retryAtMillis)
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
            retryAtMillis,
            prompts,
            LocalBackgroundBudgetKeyStore.current,
        )
    LaunchedEffect(budgetId, appInForeground) {
        if (form.hasStoredPassword && !form.usePassword && appInForeground) unlocker.unlockWithBiometrics()
    }

    LockScaffold(
        if (form.usePassword) Lucide.LockKeyhole else Lucide.FingerprintPattern,
        stringResource(Res.string.setup_unlock_your_budget),
        if (form.usePassword) {
            stringResource(Res.string.auth_budget_encrypted_enter_password, state.selectedBudget)
        } else {
            stringResource(Res.string.lock_budget_use_biometrics, state.selectedBudget, biometric)
        },
        rejections = form.rejections,
    ) {
        if (form.usePassword) {
            PasswordUnlockForm(form, progress.checking, canUseBiometrics, waitSeconds) {
                unlocker.submit(form.password, fromBiometrics = false)
            }
        } else {
            BiometricUnlockForm(form, progress.checking, waitSeconds, biometric, onUnlock = unlocker::unlockWithBiometrics)
        }
        LockTextAction(stringResource(Res.string.session_sync_recovery_choose_budget), onClick = onChooseBudget)
    }
}

@Composable
private fun rememberRetryWaitSeconds(
    mobileSession: TandemMobileSession,
    retryAtMillis: Long,
): Long {
    var nowMillis by remember { mutableStateOf(mobileSession.nowEpochMillis()) }
    LaunchedEffect(retryAtMillis) {
        while (mobileSession.nowEpochMillis() < retryAtMillis) {
            nowMillis = mobileSession.nowEpochMillis()
            delay(MILLIS_PER_SECOND)
        }
        nowMillis = mobileSession.nowEpochMillis()
    }
    return ((retryAtMillis - nowMillis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).coerceAtLeast(0)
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
    PrimaryButton(
        when {
            checking -> stringResource(Res.string.auth_unlocking)
            waitSeconds > 0 -> stringResource(Res.string.auth_try_again_in_seconds, waitSeconds)
            else -> stringResource(Res.string.auth_unlock)
        },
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
    PrimaryButton(
        when {
            checking -> stringResource(Res.string.auth_unlocking)
            waitSeconds > 0 -> stringResource(Res.string.auth_try_again_in_seconds, waitSeconds)
            else -> stringResource(Res.string.lock_unlock_with_button, biometricName)
        },
        enabled = !checking && waitSeconds == 0L,
        loading = checking,
        onClick = onUnlock,
    )
    LockTextAction(stringResource(Res.string.auth_use_password_instead)) { form.usePassword = true }
}

/** What this device calls its biometric, such as Face ID or your fingerprint. */
@Composable
private fun biometricName(authenticator: DeviceAuthenticator?): String =
    stringResource(remember(authenticator) { authenticator?.biometricKind() ?: BiometricKind.ANY }.label)

@Composable
private fun LockTextAction(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.capsule))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = tandemPalette.accent,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun LockScaffold(
    icon: ImageVector,
    title: String,
    detail: String,
    rejections: Int,
    content: @Composable () -> Unit,
) {
    val palette = tandemPalette
    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(Unit) { detectTapGestures { } }
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .shakeOnReject(rejections)
                .verticalScroll(rememberScrollState())
                .padding(TandemSpacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.large),
        ) {
            SyncStatusRing(icon, palette.accent, active = false, caption = null)
            DisplayHeadline(title, textAlign = TextAlign.Center)
            HeadlineDetail(detail, textAlign = TextAlign.Center)
            content()
        }
    }
}

/** Whether the device turned the unlock down, as opposed to it being cancelled or biometrics being unavailable. */
internal fun DeviceAuthResult.rejectsUnlock(): Boolean = this == DeviceAuthResult.NOT_RECOGNIZED || this == DeviceAuthResult.LOCKED_OUT
