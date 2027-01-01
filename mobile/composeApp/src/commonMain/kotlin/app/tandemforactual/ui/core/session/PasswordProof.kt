package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BUDGET_KEY_INCOMPLETE_ERROR
import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.opensDeviceCopy
import app.tandemforactual.api.client.opensServerCopy
import app.tandemforactual.api.client.retireUnusableBudget
import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.INVALID_DEVICE_CREDENTIAL_ERROR_CODE
import app.tandemforactual.ui.core.SERVER_TIMEOUT_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_EXPIRED_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_REQUIRED_ERROR_CODE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Whether a password was checked against the budget's own key: [proven], or refused with the reason. */
internal class PasswordProof(
    val proven: Boolean,
    val refusal: EncryptedBudgetUnlockResult? = null,
)

/**
 * Checks [password] against the budget's own key before anything opens, so a wrong one never reaches the vault. Neither
 * proven nor refused when nothing has the key: a budget not on this device yet, which its first sync checks, or one that's
 * gone from the server as well, which only its vault can.
 */
internal suspend fun TandemMobileSession.provePassword(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
): PasswordProof {
    val opens = expectedResult { opensBudget(vault, budgetId, password) }
    val error = opens.exceptionOrNull()
    return when {
        error != null -> PasswordProof(proven = false, proofFailure(error))
        opens.getOrNull() == true -> PasswordProof(proven = true)
        opens.getOrNull() == null -> PasswordProof(proven = false)
        budgetId in vaultsWithUnsentEdits() -> PasswordProof(proven = false, EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS)
        else -> PasswordProof(proven = false, EncryptedBudgetUnlockResult.WRONG_PASSWORD)
    }
}

private suspend fun TandemMobileSession.opensBudget(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
): Boolean? {
    val here = expectedResult { apiClient.opensDeviceCopy(budgetId, password) }
    val damaged = (here.exceptionOrNull() as? TandemApiException)?.errorCode in UNUSABLE_KEY_ERRORS
    val opensHere = if (damaged) null else here.getOrThrow()
    if (opensHere != null || (!damaged && !vault.hasStore(budgetId))) return opensHere
    val opensThere = apiClient.opensServerCopy(budgetId, password)
    // A copy whose key details are damaged can't open again, so it's set aside and downloaded anew.
    if (damaged && opensThere == true) apiClient.retireUnusableBudget(budgetId)
    return opensThere
}

private fun proofFailure(error: Throwable): EncryptedBudgetUnlockResult =
    when ((error as? TandemApiException)?.errorCode) {
        BUDGET_KEY_UNSUPPORTED_ERROR -> EncryptedBudgetUnlockResult.NEEDS_TANDEM_UPDATE
        ADDRESS_UNREACHABLE_ERROR_CODE, SERVER_TIMEOUT_ERROR_CODE -> EncryptedBudgetUnlockResult.NEEDS_CONNECTION
        in SIGN_IN_ERRORS -> EncryptedBudgetUnlockResult.NEEDS_SIGN_IN
        else -> EncryptedBudgetUnlockResult.FAILED
    }

/**
 * Opens a vault made with [old], after giving it [password], once that is proven to be the budget's. Nothing in it is moved,
 * so its edits keep their ids and status, and none is lost or sent twice. A vault that already takes [password], such as
 * one changed just before something else failed, simply opens.
 */
internal suspend fun TandemMobileSession.reopenReplacedVault(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    old: UnlockSecret,
): EncryptedBudgetUnlockResult =
    closedUnlessUnlocked(budgetId) {
        val first = tryUnlock(vault, budgetId, password)
        if (first.asksForVaultPassword()) changeVaultPassword(vault, budgetId, password, old) else first
    }

private suspend fun TandemMobileSession.changeVaultPassword(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    old: UnlockSecret,
): EncryptedBudgetUnlockResult {
    // Not cancellable, so the vault is never left open. Unlocking again picks up a change that was saved.
    val changed = withContext(NonCancellable) { expectedResult { vault.changePassword(budgetId, old.password, old.vaultKey, password) } }
    return when {
        changed.isFailure -> {
            EncryptedBudgetUnlockResult.FAILED
        }

        !changed.getOrThrow() -> {
            EncryptedBudgetUnlockResult.VAULT_PASSWORD_WRONG
        }

        else -> {
            tryUnlock(vault, budgetId, password).takeUnless { it.asksForVaultPassword() }
                ?: EncryptedBudgetUnlockResult.FAILED
        }
    }
}

/**
 * Tries the password kept for background work on a vault that [proven] doesn't open, as it may be the one the vault was
 * made with. Null when none is kept for this budget, or it's [proven] itself.
 */
internal suspend fun TandemMobileSession.reopenWithKeptPassword(
    vault: EncryptedBudgetVault,
    budgetId: String,
    proven: String,
    keyStore: DeviceCredentialStore?,
): EncryptedBudgetUnlockResult? {
    val kept = withContext(Dispatchers.Default) { expectedResult { BackgroundBudgetKey.decode(keyStore?.read()) }.getOrNull() }
    val password = kept?.takeIf { it.first == budgetId }?.second?.takeUnless { it == proven } ?: return null
    return reopenReplacedVault(vault, budgetId, proven, UnlockSecret(password))
}

/** Whether the budget's own password is proven, and only its vault still needs another one. */
internal fun EncryptedBudgetUnlockResult.asksForVaultPassword(): Boolean =
    this == EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD || this == EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD_FOR_PLANS

private val UNUSABLE_KEY_ERRORS = setOf(BUDGET_KEY_UNSUPPORTED_ERROR, BUDGET_KEY_INCOMPLETE_ERROR)
private val SIGN_IN_ERRORS = setOf(SIGN_IN_REQUIRED_ERROR_CODE, SIGN_IN_EXPIRED_ERROR_CODE, INVALID_DEVICE_CREDENTIAL_ERROR_CODE)
