package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.importBudgetWrites
import app.tandemforactual.ui.core.BUDGET_PASSWORD_ATTEMPTS_EXCEEDED

interface EncryptedBudgetVault {
    fun hasStore(budgetId: String): Boolean

    /** Budgets with an older vault set aside whose file is still here. Nothing can read those, so what they hold is unknown. */
    val setAsideBudgetIds: Set<String> get() = emptySet()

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

    /** Drops the key [openedKey] keeps, once the budget is locked. */
    fun forgetKey(budgetId: String) = Unit

    /**
     * Makes [newPassword] the vault's password, when [oldPassword] or [oldKey] opens it; false when neither does. The vault
     * keeps everything in it, and changes over in one write, so it always opens with one of the two.
     */
    suspend fun changePassword(
        budgetId: String,
        oldPassword: String,
        oldKey: ByteArray?,
        newPassword: String,
    ): Boolean = false

    /** Where automation seals entries for [budgetId] while it's locked; it outlives the vault's password, not the vault. */
    fun inboxFile(budgetId: String): InboxFile? = null

    /** Deletes the budget's vault and any set aside for it. */
    fun delete(budgetId: String)

    /** Deletes the budget's vault but keeps those set aside. */
    fun deleteCurrent(budgetId: String) = delete(budgetId)

    fun deleteAll()
}

interface PendingEncryptedBudget {
    val database: TandemDatabase

    suspend fun commit()

    /** Like [commit], but any vault it replaces stays on the device, locked with its own password. */
    suspend fun commitSettingAside() = commit()

    suspend fun discard()
}

internal enum class EncryptedBudgetUnlockResult {
    UNLOCKED,
    WRONG_PASSWORD,
    VAULT_KEPT_FOR_UNSENT_EDITS,

    /** The password is right, but the vault was made with another one, and holds unsent edits. */
    NEEDS_VAULT_PASSWORD,

    /** The same with no unsent edits, though it may hold plans saved only there. */
    NEEDS_VAULT_PASSWORD_FOR_PLANS,
    VAULT_PASSWORD_WRONG,
    TOO_MANY_ATTEMPTS,
    NEEDS_CONNECTION,
    NEEDS_SIGN_IN,
    NEEDS_TANDEM_UPDATE,
    FAILED,
}

internal suspend fun TandemMobileSession.unlockEncryptedBudget(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    vaultKey: ByteArray? = null,
    setVaultAside: Boolean = false,
): EncryptedBudgetUnlockResult {
    sealedInboxSource = null
    val proof = provePassword(vault, budgetId, password)
    val refusal = proof.refusal
    val opened = if (refusal == null) expectedResult { vault.open(budgetId, password, vaultKey) } else null
    val existing = opened?.getOrNull()
    if (existing != null) return useVault(vault, budgetId, password, existing)
    val question = if (vault.hasStore(budgetId)) vaultQuestion(budgetId, proof.proven, setVaultAside) else null
    val result =
        when {
            refusal != null -> refusal
            opened?.isFailure == true -> EncryptedBudgetUnlockResult.FAILED
            question != null -> question
            else -> unlockIntoNewVault(vault, budgetId, password, proof.proven)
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

private suspend fun TandemMobileSession.unlockIntoNewVault(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    proven: Boolean,
): EncryptedBudgetUnlockResult {
    val hadStore = vault.hasStore(budgetId)
    val pending = expectedResult { vault.create(budgetId, password) }.getOrNull() ?: return EncryptedBudgetUnlockResult.FAILED
    if (!hadStore) {
        val legacyWrites = mainBudgetWrites(budgetId)
        if (legacyWrites.isNotEmpty()) {
            LocalBudgetRepository(pending.database, writeLock = writeLock, now = nowEpochMillis).importBudgetWrites(legacyWrites)
        }
    }
    bindEncryptedBudgetDatabase(budgetId, pending.database)
    val saved =
        synchronize(budgetId = budgetId, encryptionPassword = password) != null &&
            expectedResult { pending.commitSettingAside() }.isSuccess
    if (saved) {
        removeBudgetFromMainStorage(budgetId)
        watchVaultUnsentEdits(budgetId)
        sealedInboxSource = budgetId to vault
        if (applySealedInbox(budgetId, password) > 0) synchronizeInBackground(budgetId, password)
    }
    return if (saved) EncryptedBudgetUnlockResult.UNLOCKED else discardNewVault(pending, hadStore && !proven)
}

/** What has to be answered before a new vault replaces one that [proven] doesn't open, or null when nothing does. */
private suspend fun TandemMobileSession.vaultQuestion(
    budgetId: String,
    proven: Boolean,
    setAside: Boolean,
): EncryptedBudgetUnlockResult? {
    val unsent = budgetId in vaultsWithUnsentEdits()
    return when {
        proven && setAside -> null
        proven && unsent -> EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD
        proven -> EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD_FOR_PLANS
        unsent -> EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS
        else -> null
    }
}

private suspend fun TandemMobileSession.discardNewVault(
    pending: PendingEncryptedBudget,
    unprovenStore: Boolean,
): EncryptedBudgetUnlockResult {
    val reachable = isServerReachable
    val rejection = budgetPasswordRejection
    unbindEncryptedBudgetDatabase()
    pending.discard()
    return when {
        rejection == BUDGET_KEY_UNSUPPORTED_ERROR -> EncryptedBudgetUnlockResult.NEEDS_TANDEM_UPDATE
        rejection == BUDGET_PASSWORD_ATTEMPTS_EXCEEDED -> EncryptedBudgetUnlockResult.TOO_MANY_ATTEMPTS
        rejection != null -> EncryptedBudgetUnlockResult.WRONG_PASSWORD
        !reachable && unprovenStore -> EncryptedBudgetUnlockResult.WRONG_PASSWORD
        !reachable -> EncryptedBudgetUnlockResult.NEEDS_CONNECTION
        else -> EncryptedBudgetUnlockResult.FAILED
    }
}
