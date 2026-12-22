package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.EditOnce
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Whether Actual encrypts the device's copy of this budget, or null when the device has no copy. */
suspend fun TandemApiClient.storedCopyEncrypted(budgetId: String): Boolean? =
    withContext(Dispatchers.IO) {
        budgetMutex.withLock {
            val files = budgetFiles ?: return@withLock null
            if (files.sealedKeyInfo(budgetId) != null) return@withLock true
            val db = files.open(budgetId) ?: return@withLock null
            try {
                ActualDirectBudget.storedFileId(db)?.let { ActualDirectBudget.storedKeyInfo(db) != null }
            } finally {
                db.close()
            }
        }
    }

/** Closes and deletes the device's copy of a budget. */
suspend fun TandemApiClient.removeBudget(budgetId: String) {
    budgetMutex.withLock {
        openBudgets.remove(budgetId).also { openBudgetsChanged() }?.close()
        budgetUnlocks.remove(budgetId)
        budgetFiles?.remove(budgetId)
    }
}

/** The Actual key of an open encrypted budget, used to wrap its planning key. */
suspend fun TandemApiClient.budgetSecret(budgetId: String): ByteArray? = budgetMutex.withLock { openBudgets[budgetId]?.keySecret }

/**
 * How Actual's server encrypts this budget now, against the key this device has it open with. It asks the server,
 * never the device's copy, which can be behind another device's change.
 */
suspend fun TandemApiClient.serverEncryption(budgetId: String): ServerBudgetEncryption {
    val file = sessionMutex.withLock { requireServer().let { client -> call { client.budgetFile(budgetId) } } }
    val serverKeyId = file.encryptKeyId ?: return ServerBudgetEncryption.OFF
    val openKeyId = budgetMutex.withLock { openBudgets[budgetId]?.keyId }
    return if (serverKeyId == openKeyId) ServerBudgetEncryption.THIS_KEY else ServerBudgetEncryption.OTHER_KEY
}

/** Sets the device's copy aside as a dated backup, for when Actual reset the budget's sync history. */
suspend fun TandemApiClient.retireBudget(budgetId: String) {
    budgetMutex.withLock {
        openBudgets.remove(budgetId).also { openBudgetsChanged() }?.close()
        budgetUnlocks.remove(budgetId)
        budgetFiles?.retire(budgetId, "reset-${now()}")
    }
}

internal suspend fun <T> TandemApiClient.edit(
    budgetId: String,
    password: String? = null,
    once: EditOnce<T>? = null,
    block: (ActualBudgetEdits) -> T,
): T {
    val budget = budget(budgetId, password)
    return call { budget.edit(today(), once, block) }
}

/** A budget edit with nothing to return, applied once however often it's sent as [operationId]. */
internal suspend fun TandemApiClient.editOnce(
    budgetId: String,
    password: String?,
    operationId: String?,
    block: (ActualBudgetEdits) -> Unit,
) = edit(budgetId, password, noOutcome(operationId), block)

/** Whether the device's copy applied the budget edit sent as [operationId], so sending it again only returns its outcome. */
suspend fun TandemApiClient.budgetEditApplied(
    budgetId: String,
    operationId: String,
    password: String?,
): Boolean = call { budget(budgetId, password, download = false).editApplied(operationId) }

/**
 * How many changes saved in the device's copy haven't reached Actual, after trying to send them when [sendFirst]. Only
 * the copy holds them, so setting it aside leaves them in that backup.
 */
suspend fun TandemApiClient.unsentBudgetChanges(
    budgetId: String,
    password: String?,
    sendFirst: Boolean = false,
): Int =
    call {
        val budget = budget(budgetId, password, download = false)
        if (sendFirst) budget.syncWhenPossible()
        budget.unsentChanges()
    }

internal suspend fun TandemApiClient.closeBudgets() =
    budgetMutex.withLock {
        openBudgets.values.forEach { runCatching { it.close() } }
        openBudgets.clear()
        budgetUnlocks.clear()
        openBudgetsChanged()
    }

internal fun TandemApiClient.openBudgetsChanged() {
    keyedBudgets.value = openBudgets.filterValues { it.keySecret != null }.keys.toSet()
}
