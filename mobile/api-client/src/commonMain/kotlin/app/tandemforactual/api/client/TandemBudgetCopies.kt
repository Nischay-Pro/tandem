package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.EditOnce
import app.tandemforactual.data.database.ActualBudgetFiles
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
        copyRemoved(budgetId)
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
suspend fun TandemApiClient.retireBudget(budgetId: String) = closingBudget(budgetId) { it.retire(budgetId, "reset-${now()}") }

/** Closes the budget, then lets [move] take its copy away. */
internal suspend fun TandemApiClient.closingBudget(
    budgetId: String,
    move: (ActualBudgetFiles) -> Unit,
) {
    budgetMutex.withLock {
        copyRemoved(budgetId)
        openBudgets.remove(budgetId).also { openBudgetsChanged() }?.close()
        budgetUnlocks.remove(budgetId)
        budgetFiles?.let(move)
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
): Boolean = budgetEditSaved(budgetId, operationId, password, Long.MAX_VALUE) == true

/** [budgetEditApplied] for an edit sent at [sentAt]: null when a copy downloaded since can't tell whether it was made. */
suspend fun TandemApiClient.budgetEditSaved(
    budgetId: String,
    operationId: String,
    password: String?,
    sentAt: Long,
): Boolean? =
    when (budgetCopyEdit(budgetId, operationId, password, sentAt)) {
        CopyEdit.NOT_SAVED -> false
        CopyEdit.UNKNOWN -> null
        CopyEdit.UNSENT, CopyEdit.CONFIRMED -> true
    }

/** What the device's copy says about the edit sent as [operationId] at [sentAt]. */
suspend fun TandemApiClient.budgetCopyEdit(
    budgetId: String,
    operationId: String,
    password: String?,
    sentAt: Long = Long.MAX_VALUE,
): CopyEdit = call { budget(budgetId, password, download = false).copyEdit(operationId, sentAt) }
