package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetKey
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

/**
 * Whether [password] gives the key of the device's copy of a budget, checked here without the server. Null when there's no
 * encrypted copy to check it against.
 */
suspend fun TandemApiClient.opensDeviceCopy(
    budgetId: String,
    password: String,
): Boolean? =
    withContext(Dispatchers.IO) {
        budgetMutex.withLock {
            val info = budgetUnlocks[budgetId]?.info ?: copyKeyInfo(budgetId)
            info?.let { opens(budgetId, it, password) }
        }
    }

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
    return info?.let { withContext(Dispatchers.IO) { budgetMutex.withLock { opens(budgetId, it, password) } } }
}

private fun TandemApiClient.opens(
    budgetId: String,
    info: ActualKeyInfo,
    password: String,
): Boolean =
    try {
        unlock(budgetId, info, password)
        true
    } catch (error: TandemApiException) {
        if (error.errorCode != BUDGET_PASSWORD_INCORRECT) throw error
        false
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

/** The key [password] gives, or the last password checked when it's null. The caller holds the budget lock. */
internal fun TandemApiClient.unlock(
    budgetId: String,
    info: ActualKeyInfo,
    password: String?,
): ActualBudgetKey {
    val checked = budgetUnlocks[budgetId]?.takeIf { it.info == info }
    val candidate = password ?: checked?.password
    if (checked != null && candidate == checked.password) return checked.key
    val key = info.unlock(candidate)
    budgetUnlocks[budgetId] = BudgetUnlock(info, candidate.orEmpty(), key)
    return key
}

/** The error code for a budget whose saved key details have no test message to check a password with. */
const val BUDGET_KEY_INCOMPLETE_ERROR = "encrypted_budget"
internal const val BUDGET_PASSWORD_INCORRECT = "budget_password_incorrect"
