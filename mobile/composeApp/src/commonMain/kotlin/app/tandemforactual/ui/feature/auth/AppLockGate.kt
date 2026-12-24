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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.BUDGET_PASSWORD_INCORRECT_ERROR_CODE
import app.tandemforactual.ui.core.security.BiometricKind
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.security.failureMessage
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.SyncStatusRing
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.shakeOnReject
import app.tandemforactual.ui.design.templates.DisplayHeadline
import app.tandemforactual.ui.design.templates.HeadlineDetail
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auth_tandem_locked
import app.tandemforactual.ui.generated.resources.auth_unlock
import app.tandemforactual.ui.generated.resources.auth_unlock_tandem
import app.tandemforactual.ui.generated.resources.lock_unlock_with
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Lucide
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
    startupLoaded: Boolean,
) {
    ForgetBudgetPasswordWhenLocked(state, mobileSession, authenticator, lockState)
    val budgetLocked = needsEncryptedBudgetUnlock(state, route)
    val lockedBehindBack = !budgetLocked && budgetLockedBehindBack(state, backTargetRoute, backProgress)
    val holdsData = holdsServerOrBudget(state, mobileSession, startupLoaded)
    val appLocked = !budgetLocked && deviceLockShown(state, authenticator != null, lockState.unlocked, holdsData)
    var prompting by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    var rejections by remember { mutableIntStateOf(0) }
    val promptTitle = stringResource(Res.string.auth_unlock_tandem)
    val unlockApp: () -> Unit = {
        if (authenticator != null && !prompting) {
            prompting = true
            failure = null
            val lock = lockState.timeoutLocks
            authenticator.authenticate(promptTitle) { result ->
                prompting = false
                if (result == DeviceAuthResult.SUCCESS) {
                    lockState.unlockFor(lock, authenticator.promptLeavesApp)
                } else {
                    failure = result.failureMessage()
                }
                if (result.rejectsUnlock()) rejections++
            }
        }
    }
    val biometricName = biometricName(authenticator)
    LaunchedEffect(appLocked, appInForeground) {
        if (appLocked && appInForeground) unlockApp()
    }
    AnimatedVisibility(appLocked, enter = EnterTransition.None, exit = fadeOut()) {
        AppLockScreen(biometricName, rejections, failure, unlockApp)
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

private fun budgetLockedBehindBack(
    state: AppState,
    backTargetRoute: AppRoute?,
    backProgress: Float,
): Boolean = backProgress > 0f && backTargetRoute != null && needsEncryptedBudgetUnlock(state, backTargetRoute)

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

/** What this device calls its biometric, such as Face ID or your fingerprint. */
@Composable
internal fun biometricName(authenticator: DeviceAuthenticator?): String =
    stringResource(remember(authenticator) { authenticator?.biometricKind() ?: BiometricKind.ANY }.label)

@Composable
internal fun LockTextAction(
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
internal fun LockScaffold(
    icon: ImageVector,
    title: String,
    detail: String,
    rejections: Int,
    content: @Composable () -> Unit,
) {
    val palette = tandemPalette
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(Unit) { detectTapGestures { } }
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        // With the keyboard open or in a short window, the form needs the room more than the picture does.
        val showsPicture = maxHeight >= LOCK_PICTURE_MIN_HEIGHT * LocalDensity.current.fontScale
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
            if (showsPicture) {
                Box(Modifier.testTag(LOCK_PICTURE_TAG)) { SyncStatusRing(icon, palette.accent, active = false, caption = null) }
            }
            DisplayHeadline(title, textAlign = TextAlign.Center)
            HeadlineDetail(detail, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, TextAlign.Center)
            content()
        }
    }
}

private val LOCK_PICTURE_MIN_HEIGHT = 600.dp
internal const val LOCK_PICTURE_TAG = "lock-picture"

/** Whether the device turned the unlock down, as opposed to it being cancelled or biometrics being unavailable. */
internal fun DeviceAuthResult.rejectsUnlock(): Boolean = this == DeviceAuthResult.NOT_RECOGNIZED || this == DeviceAuthResult.LOCKED_OUT

@Composable
private fun AppLockScreen(
    biometricName: String,
    rejections: Int,
    failure: StringResource?,
    onUnlock: () -> Unit,
) {
    LockScaffold(
        Lucide.LockKeyhole,
        stringResource(Res.string.auth_tandem_locked),
        stringResource(Res.string.lock_unlock_with, biometricName),
        rejections = rejections,
    ) {
        FieldErrorMessage(failure?.let { stringResource(it) })
        TandemActionButton(
            stringResource(Res.string.auth_unlock),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            onClick = onUnlock,
        )
    }
}
