package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.opensDeviceCopy
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.importBudgetWrites
import app.tandemforactual.ui.core.BUDGET_PASSWORD_ATTEMPTS_EXCEEDED

interface EncryptedBudgetVault {
    fun hasStore(budgetId: String): Boolean

    suspend fun open(
        budgetId: String,
        password: String,
    ): TandemDatabase?

    /** Opens with [vaultKey] when it is given and still opens the vault, skipping the slow password derivation. */
    suspend fun open(
        budgetId: String,
        password: String,
        vaultKey: ByteArray?,
    ): TandemDatabase? = open(budgetId, password)

    /** The key this vault last opened [budgetId] with, kept only for saving behind biometrics. */
    fun openedKey(budgetId: String): ByteArray? = null

    suspend fun create(
        budgetId: String,
        password: String,
    ): PendingEncryptedBudget

    /** Where automation seals entries for [budgetId] while it's locked; it outlives the vault's password, not the vault. */
    fun inboxFile(budgetId: String): InboxFile? = null

    fun delete(budgetId: String)

    fun deleteAll()
}

interface PendingEncryptedBudget {
    val database: TandemDatabase

    suspend fun commit()

    suspend fun discard()
}

internal enum class EncryptedBudgetUnlockResult {
    UNLOCKED,
    WRONG_PASSWORD,
    VAULT_KEPT_FOR_UNSENT_EDITS,
    TOO_MANY_ATTEMPTS,
    NEEDS_CONNECTION,
    NEEDS_TANDEM_UPDATE,
    FAILED,
}

internal suspend fun TandemMobileSession.unlockEncryptedBudget(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    vaultKey: ByteArray? = null,
): EncryptedBudgetUnlockResult {
    sealedInboxSource = null
    val refusal = passwordRefusal(budgetId, password)
    val opened = if (refusal == null) expectedResult { vault.open(budgetId, password, vaultKey) } else null
    val existing = opened?.getOrNull()
    if (existing != null) return useVault(vault, budgetId, password, existing)
    val result =
        when {
            refusal != null -> refusal
            opened?.isFailure == true -> EncryptedBudgetUnlockResult.FAILED
            else -> unlockIntoNewVault(vault, budgetId, password)
        }
    if (result != EncryptedBudgetUnlockResult.UNLOCKED) closeLockedCopy(budgetId)
    return result
}

private suspend fun TandemMobileSession.useVault(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    existing: TandemDatabase,
): EncryptedBudgetUnlockResult {
    bindEncryptedBudgetDatabase(budgetId, existing)
    removeBudgetFromMainStorage(budgetId)
    sealedInboxSource = budgetId to vault
    watchVaultUnsentEdits(budgetId)
    synchronizeInBackground(budgetId, password)
    return EncryptedBudgetUnlockResult.UNLOCKED
}

/**
 * Why [password] can't unlock [budgetId], or null when it can or this device has no copy to check it against. Checked
 * against the budget's own key before anything opens, so a wrong password never reaches the vault.
 */
private suspend fun TandemMobileSession.passwordRefusal(
    budgetId: String,
    password: String,
): EncryptedBudgetUnlockResult? {
    val opens = expectedResult { apiClient.opensDeviceCopy(budgetId, password) }
    val error = opens.exceptionOrNull()
    return when {
        error is TandemApiException && error.errorCode == BUDGET_KEY_UNSUPPORTED_ERROR -> EncryptedBudgetUnlockResult.NEEDS_TANDEM_UPDATE
        error != null -> EncryptedBudgetUnlockResult.FAILED
        opens.getOrNull() != false -> null
        budgetId in vaultsWithUnsentEdits() -> EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS
        else -> EncryptedBudgetUnlockResult.WRONG_PASSWORD
    }
}

private suspend fun TandemMobileSession.unlockIntoNewVault(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
): EncryptedBudgetUnlockResult {
    val hadStore = vault.hasStore(budgetId)
    if (hadStore && budgetId in vaultsWithUnsentEdits()) return EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS
    val pending = vault.create(budgetId, password)
    if (!hadStore) {
        val legacyWrites = mainBudgetWrites(budgetId)
        if (legacyWrites.isNotEmpty()) {
            LocalBudgetRepository(pending.database, writeLock = writeLock, now = nowEpochMillis).importBudgetWrites(legacyWrites)
        }
    }
    bindEncryptedBudgetDatabase(budgetId, pending.database)
    val synced = synchronize(budgetId = budgetId, encryptionPassword = password)
    if (synced == null) return discardNewVault(budgetId, password, pending, hadStore)
    pending.commit()
    removeBudgetFromMainStorage(budgetId)
    watchVaultUnsentEdits(budgetId)
    sealedInboxSource = budgetId to vault
    if (applySealedInbox(budgetId, password) > 0) synchronizeInBackground(budgetId, password)
    return EncryptedBudgetUnlockResult.UNLOCKED
}

private suspend fun TandemMobileSession.discardNewVault(
    budgetId: String,
    password: String,
    pending: PendingEncryptedBudget,
    hadStore: Boolean,
): EncryptedBudgetUnlockResult {
    val reachable = isServerReachable
    val rejection = budgetPasswordRejection
    val provenRight = expectedResult { apiClient.opensDeviceCopy(budgetId, password) }.getOrNull() == true
    unbindEncryptedBudgetDatabase()
    pending.discard()
    return when {
        rejection == BUDGET_KEY_UNSUPPORTED_ERROR -> EncryptedBudgetUnlockResult.NEEDS_TANDEM_UPDATE
        rejection == BUDGET_PASSWORD_ATTEMPTS_EXCEEDED -> EncryptedBudgetUnlockResult.TOO_MANY_ATTEMPTS
        rejection != null -> EncryptedBudgetUnlockResult.WRONG_PASSWORD
        !reachable && hadStore && !provenRight -> EncryptedBudgetUnlockResult.WRONG_PASSWORD
        !reachable -> EncryptedBudgetUnlockResult.NEEDS_CONNECTION
        else -> EncryptedBudgetUnlockResult.FAILED
    }
}
