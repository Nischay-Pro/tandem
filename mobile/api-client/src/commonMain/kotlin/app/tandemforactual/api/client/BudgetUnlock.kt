package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.markSyncFailed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A password that was checked against a budget's key, kept until the budget is locked, removed or signed out of. */
internal class BudgetUnlock(
    val info: ActualKeyInfo,
    val password: String,
    val key: ActualBudgetKey,
)

/** Ends an attempt that needs a budget's key, so the key is derived without holding the budget lock. */
private class BudgetKeyNeeded(
    val info: ActualKeyInfo,
    val password: String?,
) : IllegalStateException()

/**
 * Runs [work] under the budget lock, which guards the open budgets and their files, giving it the key [password] gives,
 * or the last password checked when it's null. When that key has to be derived first, the lock is let go meanwhile and
 * [work] starts over, unless the budget was removed, set aside or signed out of by then.
 */
internal suspend fun <T> TandemApiClient.withBudgetKey(
    budgetId: String,
    password: String?,
    work: suspend (unlock: (ActualKeyInfo) -> ActualBudgetKey) -> T,
): T {
    val copy = copyChanges(budgetId)
    var derived: BudgetUnlock? = null
    repeat(MAX_KEY_CHANGES) {
        val needed =
            try {
                return budgetMutex.withLock {
                    if (copyChanges(budgetId) != copy) refuseChangedCopy()
                    work { info -> checkedKey(budgetId, info, password, derived) }
                }
            } catch (stopped: BudgetKeyNeeded) {
                stopped
            } catch (error: TandemApiException) {
                error.cause as? BudgetKeyNeeded ?: throw error
            }
        derived = BudgetUnlock(needed.info, needed.password.orEmpty(), keyWork.key(needed.info, needed.password))
    }
    throw TandemApiException("file_has_new_key")
}

private fun TandemApiClient.refuseChangedCopy(): Nothing {
    requireServer()
    throw TandemApiException(NO_DEVICE_COPY)
}

private fun TandemApiClient.checkedKey(
    budgetId: String,
    info: ActualKeyInfo,
    password: String?,
    derived: BudgetUnlock?,
): ActualBudgetKey {
    val checked = budgetUnlocks[budgetId]?.takeIf { it.info == info }
    val candidate = password ?: checked?.password
    val unlock =
        listOfNotNull(checked, derived).firstOrNull { it.info == info && it.password == candidate }
            ?: throw BudgetKeyNeeded(info, candidate)
    budgetUnlocks[budgetId] = unlock
    return unlock.key
}

/**
 * Whether [password] gives the key of the device's copy of a budget, checked here without the server. Null when there's no
 * encrypted copy to check it against.
 */
suspend fun TandemApiClient.opensDeviceCopy(
    budgetId: String,
    password: String,
): Boolean? = opens(budgetId, password) { budgetUnlocks[budgetId]?.info ?: copyKeyInfo(budgetId) }

/**
 * Whether [password] gives the key Actual's server has for a budget, for a device copy that can't check it. Null when the
 * server no longer has the budget, or doesn't encrypt it.
 */
suspend fun TandemApiClient.opensServerCopy(
    budgetId: String,
    password: String,
): Boolean? {
    val info =
        try {
            call {
                val client = requireServer()
                val file = client.budgetFile(budgetId)
                file.encryptKeyId?.let { client.keyInfo(file.fileId) }
            }
        } catch (error: TandemApiException) {
            if (error.errorCode != "budget_unavailable") throw error
            null
        }
    return info?.let { opens(budgetId, password) { it } }
}

/** Whether [password] gives the key [keyInfo] describes, read under the budget lock; null when it gives none. */
private suspend fun TandemApiClient.opens(
    budgetId: String,
    password: String,
    keyInfo: () -> ActualKeyInfo?,
): Boolean? =
    withContext(Dispatchers.IO) {
        try {
            withBudgetKey(budgetId, password) { unlock ->
                keyInfo()?.let {
                    unlock(it)
                    true
                }
            }
        } catch (error: TandemApiException) {
            if (error.errorCode != BUDGET_PASSWORD_INCORRECT) throw error
            false
        }
    }

/**
 * Opens a budget ahead of work that holds locks other budgets wait for, so the wait for its key isn't spent inside them.
 * [password] is checked even when the budget is already open.
 */
suspend fun TandemApiClient.openAhead(
    budgetId: String,
    password: String,
) {
    budget(budgetId, password)
}

/**
 * Opens a budget's device copy ahead of a background sync. A first download is left to the sync, which no erase overlaps.
 * A failure is recorded in [repository], as the sync that can't start would.
 */
suspend fun TandemApiClient.openAheadOfSync(
    budgetId: String,
    password: String,
    repository: LocalBudgetRepository,
) {
    val began = signedInErasures
    try {
        budget(budgetId, password, download = false)
    } catch (error: TandemApiException) {
        if (error.errorCode == NO_DEVICE_COPY) return
        repository.markSyncFailed(budgetId, error.errorCode, began)
        throw error
    }
}

private fun TandemApiClient.copyKeyInfo(budgetId: String): ActualKeyInfo? {
    val sealed = budgetFiles?.sealedKeyInfo(budgetId)
    if (sealed != null) return ActualDirectBudget.decodeKeyInfo(sealed)
    return budgetFiles?.open(budgetId)?.let { db ->
        try {
            ActualDirectBudget.storedKeyInfo(db)
        } finally {
            db.close()
        }
    }
}

/**
 * Closes an encrypted budget's copy and forgets its key and password, once work already using it is done. Nothing happens
 * if the budget was unlocked again by then.
 */
suspend fun TandemApiClient.lockBudget(
    budgetId: String,
    stillLocked: () -> Boolean,
) {
    sessionMutex.withLock {
        budgetMutex.withLock {
            if (stillLocked()) {
                budgetUnlocks.remove(budgetId)
                openBudgets.remove(budgetId).also { openBudgetsChanged() }?.close()
            }
        }
    }
}

/** The error code for a budget whose saved key details have no test message to check a password with. */
const val BUDGET_KEY_INCOMPLETE_ERROR = "encrypted_budget"
internal const val BUDGET_PASSWORD_INCORRECT = "budget_password_incorrect"
internal const val NO_DEVICE_COPY = "no_device_copy"

/** How often a budget's key may change while it's being derived before giving up. */
private const val MAX_KEY_CHANGES = 3
