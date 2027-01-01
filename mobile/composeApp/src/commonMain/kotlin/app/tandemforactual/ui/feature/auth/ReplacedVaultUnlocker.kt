@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.platform.elapsedMillisSinceBoot
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.session.EncryptedBudgetUnlockResult
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UnlockSecret
import app.tandemforactual.ui.core.session.dropUnlock
import app.tandemforactual.ui.core.session.reopenReplacedVault
import app.tandemforactual.ui.core.session.unlockEncryptedBudget
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auth_open_without_copy
import app.tandemforactual.ui.generated.resources.auth_open_without_copy_confirm
import app.tandemforactual.ui.generated.resources.auth_open_without_copy_dismiss
import app.tandemforactual.ui.generated.resources.auth_open_without_copy_message
import app.tandemforactual.ui.generated.resources.auth_open_without_copy_saved
import app.tandemforactual.ui.generated.resources.auth_open_without_copy_title
import app.tandemforactual.ui.generated.resources.auth_other_password
import app.tandemforactual.ui.generated.resources.auth_try_again_in_seconds
import app.tandemforactual.ui.generated.resources.auth_try_saved_password
import app.tandemforactual.ui.generated.resources.auth_unlock
import app.tandemforactual.ui.generated.resources.auth_unlocking
import app.tandemforactual.ui.generated.resources.setup_password
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Gets into a vault made with another password, or past it, for someone who proved the budget's own password. */
internal class ReplacedVaultUnlocker(
    private val state: AppState,
    private val session: TandemMobileSession,
    private val authenticator: DeviceAuthenticator?,
    private val vault: EncryptedBudgetVault,
    private val lockState: AppLockState,
    private val form: EncryptedBudgetUnlockForm,
    private val progress: EncryptedBudgetUnlockProgress,
    private val scope: CoroutineScope,
    private val promptTitle: String,
    private val elapsedMillis: () -> Long = ::elapsedMillisSinceBoot,
    private val onUnlocked: (password: String) -> Unit,
) {
    private val budgetId = state.selectedBudgetId
    private val secretId = budgetPasswordSecretId(budgetId)

    fun submit(typed: String) =
        attempt { proven ->
            session.reopenReplacedVault(vault, budgetId, proven, UnlockSecret(typed)).also {
                if (it == EncryptedBudgetUnlockResult.VAULT_PASSWORD_WRONG) {
                    state.countUnlockFailure(elapsedMillis())
                    form.rejections++
                }
            }
        }

    /** Tries the saved password, which may be the one the vault was made with. It's never deleted for not being. */
    fun trySaved() {
        if (authenticator == null || progress.prompting || progress.checking) return
        progress.prompting = true
        val lock = lockState.timeoutLocks
        authenticator.readSecret(secretId, promptTitle) { secret ->
            progress.prompting = false
            if (lockState.lockedSince(lock)) return@readSecret
            if (secret == null) {
                form.savedMayOpenVault = authenticator.hasStoredSecret(secretId)
            } else {
                attempt { proven ->
                    val result = session.reopenReplacedVault(vault, budgetId, proven, UnlockSecret.decode(secret))
                    val refused = result == EncryptedBudgetUnlockResult.VAULT_PASSWORD_WRONG
                    if (refused) {
                        form.savedMayOpenVault = false
                        form.savedWasRefused = true
                    }
                    result.takeUnless { refused }
                }
            }
        }
    }

    fun openWithoutCopy() = attempt { proven -> session.unlockEncryptedBudget(vault, budgetId, proven, setVaultAside = true) }

    private fun attempt(check: suspend (proven: String) -> EncryptedBudgetUnlockResult?) {
        val proven = form.provenPassword
        if (proven == null || progress.checking || state.unlockWait.left(elapsedMillis()) > 0L) return
        progress.checking = true
        val lock = lockState.timeoutLocks
        form.error = null
        progress.check =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val result = check(proven)
                    if (lockState.lockedSince(lock)) return@launch session.dropUnlock(budgetId)
                    if (result == EncryptedBudgetUnlockResult.UNLOCKED) {
                        form.provenPassword = null
                        onUnlocked(proven)
                    } else {
                        form.error = result?.let { vaultUnlockError(it, fromBiometrics = false) }
                    }
                } finally {
                    progress.checking = false
                }
            }
    }
}

/** Asks for the password this device's copy was last opened with, or offers to go on without what only it holds. */
@Composable
internal fun ReplacedVaultForm(
    form: EncryptedBudgetUnlockForm,
    checking: Boolean,
    waitSeconds: Long,
    budgetName: String,
    waiting: Int,
    unlocker: ReplacedVaultUnlocker,
) {
    var confirming by remember { mutableStateOf(false) }
    val ready = form.password.isNotBlank() && !checking && waitSeconds == 0L
    LaunchedEffect(Unit) { if (form.savedMayOpenVault) unlocker.trySaved() }
    TextFieldCard(
        stringResource(Res.string.auth_other_password),
        form.password,
        {
            form.password = it
            form.error = null
        },
        TextFieldOptions(
            placeholder = stringResource(Res.string.setup_password),
            isSecret = true,
            onSubmit = { if (ready) unlocker.submit(form.password) },
        ),
    )
    FieldErrorMessage(form.error?.resolve())
    TandemActionButton(
        when {
            checking -> stringResource(Res.string.auth_unlocking)
            waitSeconds > 0 -> stringResource(Res.string.auth_try_again_in_seconds, waitSeconds)
            else -> stringResource(Res.string.auth_unlock)
        },
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = ready,
        loading = checking,
    ) { unlocker.submit(form.password) }
    if (form.savedMayOpenVault) LockTextAction(stringResource(Res.string.auth_try_saved_password), onClick = unlocker::trySaved)
    LockTextAction(stringResource(Res.string.auth_open_without_copy)) { if (!checking) confirming = true }
    if (confirming) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.auth_open_without_copy_title),
            message = stringResource(Res.string.auth_open_without_copy_message, budgetName),
            confirmLabel = stringResource(Res.string.auth_open_without_copy_confirm),
            dismissLabel = stringResource(Res.string.auth_open_without_copy_dismiss),
            onDismissRequest = { confirming = false },
            content = {
                if (waiting > 0) {
                    val lost = pluralStringResource(Res.plurals.auth_open_without_copy_saved, waiting, waiting)
                    InlineMessage(lost, InlineMessageKind.WARNING)
                }
            },
            onConfirm = {
                confirming = false
                unlocker.openWithoutCopy()
            },
        )
    }
}
