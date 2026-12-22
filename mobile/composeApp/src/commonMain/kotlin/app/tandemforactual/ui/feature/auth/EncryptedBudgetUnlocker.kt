package app.tandemforactual.ui.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.ui.core.BUDGET_PASSWORD_INCORRECT_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.EncryptedBudgetUnlockResult
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UnlockSecret
import app.tandemforactual.ui.core.session.asksForVaultPassword
import app.tandemforactual.ui.core.session.closedUnlessUnlocked
import app.tandemforactual.ui.core.session.dropUnlock
import app.tandemforactual.ui.core.session.reopenWithKeptPassword
import app.tandemforactual.ui.core.session.tryUnlock
import app.tandemforactual.ui.core.session.unlockSecret
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.forgetChangedBackgroundPassword
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auth_other_password_wrong
import app.tandemforactual.ui.generated.resources.auth_password_check_failed
import app.tandemforactual.ui.generated.resources.auth_password_rejected_changes_kept
import app.tandemforactual.ui.generated.resources.auth_saved_password_stopped_working
import app.tandemforactual.ui.generated.resources.auth_too_many_attempts
import app.tandemforactual.ui.generated.resources.auth_unlock_needs_connection
import app.tandemforactual.ui.generated.resources.auth_unlock_needs_sign_in
import app.tandemforactual.ui.generated.resources.session_api_budget_key_unsupported
import app.tandemforactual.ui.generated.resources.unlock_budget_password_rejected
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the encrypted-budget unlock screen shows for one budget. */
internal class EncryptedBudgetUnlockForm(
    hasStoredPassword: Boolean,
    rememberWithBiometrics: Boolean,
    error: UiText?,
) {
    var hasStoredPassword by mutableStateOf(hasStoredPassword)
    var rememberWithBiometrics by mutableStateOf(rememberWithBiometrics)
    var usePassword by mutableStateOf(!hasStoredPassword)
    var password by mutableStateOf("")
    var error by mutableStateOf(error)

    /** The budget's right password, once proven, while its vault still needs the one it was made with. */
    var provenPassword by mutableStateOf<String?>(null)

    /** Whether the saved password hasn't been tried on that vault yet. */
    var savedMayOpenVault by mutableStateOf(false)

    /** Whether the saved password was refused, so nothing but the vault on this device could still need it. */
    var savedWasRefused = false
    var vaultHasUnsentEdits by mutableStateOf(false)
    var rejections by mutableIntStateOf(0)
}

/** The system prompt titles for reading, re-saving and first saving a budget's password behind biometrics. */
internal class UnlockPromptTitles(
    val unlock: String,
    val speedUp: String,
    val remember: String,
)

/** Whether an unlock check or a biometric prompt is in flight. */
internal class EncryptedBudgetUnlockProgress {
    var checking by mutableStateOf(false)
    var prompting by mutableStateOf(false)
    var check: Job? = null

    /** Stops waiting for a check; what it finds later is dropped. */
    fun cancel() {
        check?.cancel()
    }

    /** The lock the last check was started for, by [AppLockState.timeoutLocks]. What it finds opens no later one. */
    var startedForLock = 0
}

/** Checks a candidate budget password, by the vault when there is one and by syncing otherwise. */
internal class EncryptedBudgetUnlocker(
    private val state: AppState,
    private val mobileSession: TandemMobileSession,
    private val authenticator: DeviceAuthenticator?,
    private val vault: EncryptedBudgetVault?,
    private val lockState: AppLockState,
    private val onUnlocked: () -> Unit,
    private val form: EncryptedBudgetUnlockForm,
    private val progress: EncryptedBudgetUnlockProgress,
    private val scope: CoroutineScope,
    private val canUseBiometrics: Boolean,
    private val retryAtMillis: Long,
    private val prompts: UnlockPromptTitles,
    private val backgroundKeyStore: DeviceCredentialStore? = null,
) {
    private val budgetId = state.selectedBudgetId
    private val secretId = budgetPasswordSecretId(budgetId)

    fun submit(
        candidate: String,
        fromBiometrics: Boolean,
        vaultKey: ByteArray? = null,
    ) {
        if (candidate.isBlank() || progress.checking || waitingToRetry()) return
        progress.checking = true
        progress.startedForLock = lockState.timeoutLocks
        form.error = null
        progress.check =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    if (vault != null) {
                        val result = state.unlockVault(mobileSession, vault, budgetId, candidate, vaultKey, backgroundKeyStore)
                        if (lockState.lockedSince(progress.startedForLock)) return@launch mobileSession.dropUnlock(budgetId)
                        progress.checking = false
                        applyVaultResult(result, candidate, fromBiometrics)
                        if (result == EncryptedBudgetUnlockResult.UNLOCKED && fromBiometrics && vaultKey == null) keepVaultKey(candidate)
                    } else {
                        unlockBySync(candidate, fromBiometrics)
                    }
                } finally {
                    progress.checking = false
                }
            }
    }

    fun unlockWithBiometrics() {
        if (authenticator != null && readyToPrompt()) {
            progress.prompting = true
            val lock = lockState.timeoutLocks
            authenticator.readSecret(secretId, prompts.unlock) { secret ->
                progress.prompting = false
                if (lockState.lockedSince(lock)) return@readSecret
                if (secret == null) {
                    if (authenticator.hasStoredSecret(secretId).not()) {
                        form.hasStoredPassword = false
                        form.usePassword = true
                    }
                } else {
                    val saved = UnlockSecret.decode(secret)
                    submit(saved.password, fromBiometrics = true, vaultKey = saved.vaultKey)
                }
            }
        }
    }

    private fun waitingToRetry(): Boolean = mobileSession.nowEpochMillis() < retryAtMillis

    private fun readyToPrompt(): Boolean = !progress.prompting && !progress.checking && !waitingToRetry()

    /** Saves the vault's key with a password kept before keys were saved, so later biometric unlocks open faster. */
    private fun keepVaultKey(password: String) {
        if (vault?.openedKey(budgetId) == null || !canUseBiometrics) return
        authenticator?.storeSecret(secretId, unlockSecret(vault, budgetId, password), prompts.speedUp) {}
    }

    private fun applyVaultResult(
        result: EncryptedBudgetUnlockResult,
        candidate: String,
        fromBiometrics: Boolean,
    ) {
        if (result == EncryptedBudgetUnlockResult.UNLOCKED) {
            rememberChoice(candidate, fromBiometrics)
            return
        }
        if (result.asksForVaultPassword()) {
            form.vaultHasUnsentEdits = result == EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD
            form.password = ""
            form.savedMayOpenVault = !fromBiometrics && form.hasStoredPassword
            form.provenPassword = candidate
            return
        }
        if (result.rejectsPassword()) {
            // The vault on this device may open with no other password than the saved one.
            val forget = result == EncryptedBudgetUnlockResult.WRONG_PASSWORD && vault?.hasStore(budgetId) != true
            rejectStoredPassword(fromBiometrics, forget)
        }
        if (result.rejectsPassword() || result == EncryptedBudgetUnlockResult.TOO_MANY_ATTEMPTS) form.rejections++
        form.error = vaultUnlockError(result, fromBiometrics)
    }

    private suspend fun unlockBySync(
        candidate: String,
        fromBiometrics: Boolean,
    ) {
        val synced = mobileSession.synchronize(budgetId = budgetId, encryptionPassword = candidate) != null
        if (lockState.lockedSince(progress.startedForLock)) return mobileSession.dropUnlock(budgetId)
        val offlineCheck =
            if (!synced && !mobileSession.isServerReachable) {
                withContext(Dispatchers.Default) { authenticator?.matchesPasswordCheck(secretId, candidate) }
            } else {
                null
            }
        if (synced) withContext(Dispatchers.Default) { authenticator?.rememberPasswordCheck(secretId, candidate) }
        if (mobileSession.budgetPasswordRejection == BUDGET_PASSWORD_INCORRECT_ERROR_CODE) authenticator?.forgetPasswordCheck(secretId)
        progress.checking = false
        if (encryptedBudgetUnlockAccepted(synced, mobileSession.isServerReachable, offlineCheck)) {
            rememberChoice(candidate, fromBiometrics)
        } else {
            showSyncUnlockFailure(offlineCheck, fromBiometrics)
        }
    }

    private fun showSyncUnlockFailure(
        offlineCheck: Boolean?,
        fromBiometrics: Boolean,
    ) {
        val reachable = mobileSession.isServerReachable
        when {
            mobileSession.budgetPasswordRejection == BUDGET_KEY_UNSUPPORTED_ERROR -> {
                form.error = vaultUnlockError(EncryptedBudgetUnlockResult.NEEDS_TANDEM_UPDATE, fromBiometrics)
            }

            !reachable && offlineCheck == null -> {
                form.error = vaultUnlockError(EncryptedBudgetUnlockResult.NEEDS_CONNECTION, fromBiometrics)
            }

            reachable && mobileSession.budgetPasswordRejection == null -> {
                form.error = vaultUnlockError(EncryptedBudgetUnlockResult.FAILED, fromBiometrics)
            }

            else -> {
                rejectStoredPassword(fromBiometrics)
                form.rejections++
                form.error = uiText(Res.string.unlock_budget_password_rejected)
            }
        }
    }

    private fun unlockWith(
        candidate: String,
        lock: Int = progress.startedForLock,
    ) {
        if (lockState.lockedSince(lock)) return
        state.unlockFailureCount = 0
        state.unlockRetryAtEpochMillis = 0L
        state.encryptedPassword = candidate
        mobileSession.sessionScope.launch { state.forgetChangedBackgroundPassword(backgroundKeyStore, budgetId, candidate) }
        lockState.unlock()
        onUnlocked()
    }

    internal fun rememberChoice(
        candidate: String,
        fromBiometrics: Boolean,
    ) {
        when {
            fromBiometrics || authenticator == null -> {
                state.biometricLockEnabled = biometricUnlockAfterUnlock(state.biometricLockEnabled, fromBiometrics, kept = null)
                unlockWith(candidate)
            }

            form.rememberWithBiometrics && canUseBiometrics -> {
                val lock = progress.startedForLock
                authenticator.storeSecret(
                    secretId,
                    unlockSecret(vault, budgetId, candidate),
                    prompts.remember,
                ) { stored ->
                    if (!stored && form.savedWasRefused) authenticator.deleteSecret(secretId)
                    state.biometricLockEnabled = biometricUnlockAfterUnlock(state.biometricLockEnabled, false, kept = stored.takeIf { it })
                    unlockWith(candidate, lock)
                }
            }

            else -> {
                authenticator.deleteSecret(secretId)
                state.biometricLockEnabled =
                    biometricUnlockAfterPasswordChoice(
                        current = state.biometricLockEnabled,
                        canStorePassword = canUseBiometrics,
                        rememberPassword = form.rememberWithBiometrics,
                    )
                unlockWith(candidate)
            }
        }
    }

    private fun rejectStoredPassword(
        fromBiometrics: Boolean,
        forget: Boolean = true,
    ) {
        state.countUnlockFailure(mobileSession.nowEpochMillis())
        if (fromBiometrics) {
            form.savedWasRefused = true
            if (forget) {
                authenticator?.deleteSecret(secretId)
                form.hasStoredPassword = false
            }
            form.usePassword = true
        }
    }
}

/**
 * Unlocks [vault] with [candidate]. When that is right but the vault needs another password, tries the one kept for
 * background work first, and forgets it when it's no use.
 */
private suspend fun AppState.unlockVault(
    session: TandemMobileSession,
    vault: EncryptedBudgetVault,
    budgetId: String,
    candidate: String,
    vaultKey: ByteArray?,
    keyStore: DeviceCredentialStore?,
): EncryptedBudgetUnlockResult =
    session.closedUnlessUnlocked(budgetId) {
        val result = session.tryUnlock(vault, budgetId, candidate, vaultKey)
        val kept = if (result.asksForVaultPassword()) session.reopenWithKeptPassword(vault, budgetId, candidate, keyStore) else null
        if (kept == EncryptedBudgetUnlockResult.VAULT_PASSWORD_WRONG) forgetChangedBackgroundPassword(keyStore, budgetId, candidate)
        kept?.takeIf { it == EncryptedBudgetUnlockResult.UNLOCKED } ?: result
    }

/** Counts a wrong password, which makes the next try wait after every few. */
internal fun AppState.countUnlockFailure(nowEpochMillis: Long) {
    unlockFailureCount += 1
    unlockWaitMillis(unlockFailureCount).takeIf { it > 0 }?.let { unlockRetryAtEpochMillis = nowEpochMillis + it }
}

/**
 * The Biometric unlock setting after an encrypted budget unlocks: on when biometrics unlocked it or its password was
 * just kept behind biometrics, off when the person chose not to keep it, otherwise unchanged.
 */
internal fun biometricUnlockAfterUnlock(
    current: Boolean,
    fromBiometrics: Boolean,
    kept: Boolean?,
): Boolean = fromBiometrics || (kept ?: current)

/** A hidden remember-password option must leave the separate app-lock preference alone. */
internal fun biometricUnlockAfterPasswordChoice(
    current: Boolean,
    canStorePassword: Boolean,
    rememberPassword: Boolean,
): Boolean =
    biometricUnlockAfterUnlock(
        current = current,
        fromBiometrics = false,
        kept = rememberPassword.takeIf { canStorePassword },
    )

/** Whether [this] counts as a wrong password: it adds to the wait before the next try and drops a saved password. */
internal fun EncryptedBudgetUnlockResult.rejectsPassword(): Boolean =
    this == EncryptedBudgetUnlockResult.WRONG_PASSWORD || this == EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS

internal fun vaultUnlockError(
    result: EncryptedBudgetUnlockResult,
    fromBiometrics: Boolean,
): UiText? =
    when (result) {
        EncryptedBudgetUnlockResult.UNLOCKED -> {
            null
        }

        EncryptedBudgetUnlockResult.WRONG_PASSWORD -> {
            if (fromBiometrics) {
                uiText(Res.string.auth_saved_password_stopped_working)
            } else {
                uiText(Res.string.unlock_budget_password_rejected)
            }
        }

        EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS -> {
            uiText(Res.string.auth_password_rejected_changes_kept)
        }

        EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD, EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD_FOR_PLANS -> {
            null
        }

        EncryptedBudgetUnlockResult.VAULT_PASSWORD_WRONG -> {
            uiText(Res.string.auth_other_password_wrong)
        }

        EncryptedBudgetUnlockResult.TOO_MANY_ATTEMPTS -> {
            uiText(Res.string.auth_too_many_attempts)
        }

        EncryptedBudgetUnlockResult.NEEDS_CONNECTION -> {
            uiText(Res.string.auth_unlock_needs_connection)
        }

        EncryptedBudgetUnlockResult.NEEDS_SIGN_IN -> {
            uiText(Res.string.auth_unlock_needs_sign_in)
        }

        EncryptedBudgetUnlockResult.NEEDS_TANDEM_UPDATE -> {
            uiText(Res.string.session_api_budget_key_unsupported)
        }

        EncryptedBudgetUnlockResult.FAILED -> {
            uiText(Res.string.auth_password_check_failed)
        }
    }
