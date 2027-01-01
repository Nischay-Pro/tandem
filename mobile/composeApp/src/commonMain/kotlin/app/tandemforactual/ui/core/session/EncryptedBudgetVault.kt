package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.importBudgetWrites
import app.tandemforactual.ui.core.BUDGET_PASSWORD_ATTEMPTS_EXCEEDED
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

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

private val VAULT_FILE_NAME = Regex("""budget-[0-9A-Fa-f-]{36}\.db(-wal|-shm|-journal)?""")

/** Whether [name] is a file of a vault, which erasing everything deletes even when no saved entry names it. */
fun isVaultFile(name: String): Boolean = VAULT_FILE_NAME.matches(name)

internal enum class EncryptedBudgetUnlockResult {
    UNLOCKED,
    WRONG_PASSWORD,
    VAULT_KEPT_FOR_UNSENT_EDITS,

    /** The password is right, but the vault was made with another one, and holds unsent edits or saved transactions. */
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

/** Unlocks [budgetId] with [password]. Cancelling at any point leaves it locked, with nothing opened or saved. */
internal suspend fun TandemMobileSession.unlockEncryptedBudget(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    vaultKey: ByteArray? = null,
    setVaultAside: Boolean = false,
): EncryptedBudgetUnlockResult = closedUnlessUnlocked(budgetId) { tryUnlock(vault, budgetId, password, vaultKey, setVaultAside) }

/** Runs [unlock], which may try more than once, and closes the budget's copy at the end unless that unlocked it. */
internal suspend fun TandemMobileSession.closedUnlessUnlocked(
    budgetId: String,
    unlock: suspend () -> EncryptedBudgetUnlockResult,
): EncryptedBudgetUnlockResult {
    var result: EncryptedBudgetUnlockResult? = null
    try {
        result = unlock()
        return result
    } finally {
        if (result != EncryptedBudgetUnlockResult.UNLOCKED) closeLockedCopy(budgetId)
    }
}

/** One try of [unlockEncryptedBudget] that leaves closing the copy to [closedUnlessUnlocked], so its key is derived once. */
internal suspend fun TandemMobileSession.tryUnlock(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    vaultKey: ByteArray? = null,
    setVaultAside: Boolean = false,
): EncryptedBudgetUnlockResult {
    sealedInboxSource = null
    val proof = provePassword(vault, budgetId, password)
    return proof.refusal ?: openVault(vault, budgetId, password, vaultKey, proof.proven, setVaultAside)
}

private suspend fun TandemMobileSession.openVault(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    vaultKey: ByteArray?,
    proven: Boolean,
    setAside: Boolean,
): EncryptedBudgetUnlockResult {
    // Not cancellable, so what it opens is never lost before it can be closed.
    val opened = withContext(NonCancellable) { expectedResult { vault.open(budgetId, password, vaultKey) } }
    val existing = opened.getOrNull()
    val question = if (existing == null && vault.hasStore(budgetId)) vaultQuestion(vault, budgetId, proven, setAside) else null
    return when {
        existing != null -> useVault(vault, budgetId, password, existing)
        opened.isFailure -> EncryptedBudgetUnlockResult.FAILED
        else -> question ?: unlockIntoNewVault(vault, budgetId, password, proven)
    }
}

/** Runs [work], and when it's cancelled unbinds [budgetId], then runs [undo] with whether it had been bound. */
private suspend fun <T> TandemMobileSession.undoneWhenCancelled(
    budgetId: String,
    undo: suspend (wasBound: Boolean) -> Unit,
    work: suspend () -> T,
): T =
    try {
        currentCoroutineContext().ensureActive()
        work()
    } catch (error: CancellationException) {
        withContext(NonCancellable) {
            val wasBound = boundEncryptedBudgetId == budgetId
            if (wasBound) unbindEncryptedBudgetDatabase()
            undo(wasBound)
        }
        throw error
    }

private fun closeUnused(
    vault: EncryptedBudgetVault,
    budgetId: String,
    opened: TandemDatabase,
) {
    vault.forgetKey(budgetId)
    runCatching { opened.closeDatabase() }
}

private suspend fun TandemMobileSession.useVault(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    existing: TandemDatabase,
): EncryptedBudgetUnlockResult =
    undoneWhenCancelled(budgetId, undo = { wasBound -> if (!wasBound) closeUnused(vault, budgetId, existing) }) {
        bindEncryptedBudgetDatabase(budgetId, existing)
        scheduleActionEncryptionPasswords[budgetId] = password
        removeBudgetFromMainStorage(budgetId)
        sealedInboxSource = budgetId to vault
        watchVaultUnsentEdits(budgetId)
        synchronizeInBackground(budgetId, password)
        EncryptedBudgetUnlockResult.UNLOCKED
    }

private suspend fun TandemMobileSession.unlockIntoNewVault(
    vault: EncryptedBudgetVault,
    budgetId: String,
    password: String,
    proven: Boolean,
): EncryptedBudgetUnlockResult {
    val hadStore = vault.hasStore(budgetId)
    val created = withContext(NonCancellable) { expectedResult { vault.create(budgetId, password) } }
    val pending = created.getOrNull() ?: return EncryptedBudgetUnlockResult.FAILED
    var saved = false
    return undoneWhenCancelled(budgetId, undo = { if (!saved) pending.discard() }) {
        if (!hadStore) {
            val legacyWrites = mainBudgetWrites(budgetId)
            if (legacyWrites.isNotEmpty()) {
                LocalBudgetRepository(pending.database, writeLock = writeLock, now = nowEpochMillis).importBudgetWrites(legacyWrites)
            }
        }
        earlierCopies.uncommittedVault = budgetId
        try {
            bindEncryptedBudgetDatabase(budgetId, pending.database, saved = false)
            if (synchronize(budgetId = budgetId, encryptionPassword = password) != null) {
                withContext(NonCancellable) { saved = expectedResult { pending.commitSettingAside() }.isSuccess }
            }
        } finally {
            earlierCopies.uncommittedVault = null
        }
        if (saved) {
            removeBudgetFromMainStorage(budgetId)
            watchVaultUnsentEdits(budgetId)
            if (boundEncryptedDatabase === pending.database) watchVaultPlans(budgetId, pending.database)
            sealedInboxSource = budgetId to vault
            withSynchronizationLock { settleEarlierCopies(budgetId) }
            if (applySealedInbox(budgetId, password) > 0) synchronizeInBackground(budgetId, password)
            EncryptedBudgetUnlockResult.UNLOCKED
        } else {
            discardNewVault(budgetId, pending, hadStore && !proven)
        }
    }
}

/** What has to be answered before a new vault replaces one that [proven] doesn't open, or null when nothing does. */
private suspend fun TandemMobileSession.vaultQuestion(
    vault: EncryptedBudgetVault,
    budgetId: String,
    proven: Boolean,
    setAside: Boolean,
): EncryptedBudgetUnlockResult? {
    val unsent = budgetId in vaultsWithUnsentEdits() || sealedWaitingCount(budgetId, vault) > 0
    return when {
        proven && setAside -> null
        proven && unsent -> EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD
        proven -> EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD_FOR_PLANS
        unsent -> EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS
        else -> null
    }
}

private suspend fun TandemMobileSession.discardNewVault(
    budgetId: String,
    pending: PendingEncryptedBudget,
    unprovenStore: Boolean,
): EncryptedBudgetUnlockResult {
    val reachable = isServerReachable
    val rejection = budgetPasswordRejection
    if (boundEncryptedBudgetId == budgetId) unbindEncryptedBudgetDatabase()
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
