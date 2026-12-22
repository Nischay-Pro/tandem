package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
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
    val existing = vault.open(budgetId, password, vaultKey) ?: return unlockIntoNewVault(vault, budgetId, password)
    bindEncryptedBudgetDatabase(budgetId, existing)
    removeBudgetFromMainStorage(budgetId)
    sealedInboxSource = budgetId to vault
    watchVaultUnsentEdits(budgetId)
    synchronizeInBackground(budgetId, password)
    return EncryptedBudgetUnlockResult.UNLOCKED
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
    if (synchronize(budgetId = budgetId, encryptionPassword = password) == null) return discardNewVault(pending, hadStore)
    pending.commit()
    removeBudgetFromMainStorage(budgetId)
    watchVaultUnsentEdits(budgetId)
    sealedInboxSource = budgetId to vault
    if (applySealedInbox(budgetId, password) > 0) synchronizeInBackground(budgetId, password)
    return EncryptedBudgetUnlockResult.UNLOCKED
}

private suspend fun TandemMobileSession.discardNewVault(
    pending: PendingEncryptedBudget,
    hadStore: Boolean,
): EncryptedBudgetUnlockResult {
    val reachable = isServerReachable
    val rejection = budgetPasswordRejection
    unbindEncryptedBudgetDatabase()
    pending.discard()
    return when {
        rejection == BUDGET_KEY_UNSUPPORTED_ERROR -> EncryptedBudgetUnlockResult.NEEDS_TANDEM_UPDATE
        rejection == BUDGET_PASSWORD_ATTEMPTS_EXCEEDED -> EncryptedBudgetUnlockResult.TOO_MANY_ATTEMPTS
        rejection != null -> EncryptedBudgetUnlockResult.WRONG_PASSWORD
        !reachable && hadStore -> EncryptedBudgetUnlockResult.WRONG_PASSWORD
        !reachable -> EncryptedBudgetUnlockResult.NEEDS_CONNECTION
        else -> EncryptedBudgetUnlockResult.FAILED
    }
}
