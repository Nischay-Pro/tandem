package app.tandemforactual.api.client

import androidx.sqlite.SQLiteException
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.SetAsideCopy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A copy of the same Actual file as an open budget, from before a sync reset gave the file a new sync group. [current]
 * unless only a set aside copy is left; [nowEncrypted] when the open budget is encrypted.
 */
data class EarlierBudgetCopy(
    val budgetId: String,
    val current: Boolean,
    val nowEncrypted: Boolean,
)

/** Whether the device still has a copy of [budgetId], a set aside one included. */
suspend fun TandemApiClient.hasDeviceCopy(budgetId: String): Boolean =
    withContext(Dispatchers.IO) { budgetMutex.withLock { budgetFiles?.budgetIds?.contains(budgetId) == true } }

/** The Actual file the open [budgetId] holds, which stays the same through a sync reset. */
suspend fun TandemApiClient.openFileId(budgetId: String): String? = budgetMutex.withLock { openBudgets[budgetId]?.fileId }

/**
 * The device's other copies of the Actual file the open [budgetId] holds, which keeps its id through a sync reset. An
 * encrypted copy can't say which file it holds without its old key, so it's never among them.
 */
suspend fun TandemApiClient.earlierBudgetCopies(budgetId: String): List<EarlierBudgetCopy> =
    withContext(Dispatchers.IO) {
        budgetMutex.withLock {
            val files = budgetFiles ?: return@withLock emptyList()
            val open = openBudgets[budgetId] ?: return@withLock emptyList()
            (files.budgetIds - budgetId).mapNotNull { files.copyOf(it, open.fileId, open.keySecret != null) }
        }
    }

private fun ActualBudgetFiles.copyOf(
    budgetId: String,
    fileId: String,
    nowEncrypted: Boolean,
): EarlierBudgetCopy? =
    runCatching {
        if (sealedKeyInfo(budgetId) != null) return null
        val current = open(budgetId)?.holds(fileId)
        val held = current ?: setAsideCopies(budgetId).any { it.keyInfo == null && it.holds(fileId) }
        EarlierBudgetCopy(budgetId, current != null, nowEncrypted).takeIf { held }
    }.getOrNull()

/** False for a damaged one, which mustn't hide the other copies. */
private fun SetAsideCopy.holds(fileId: String): Boolean =
    try {
        open(null).holds(fileId)
    } catch (_: SQLiteException) {
        false
    }

/** Whether this copy, closed afterwards, is one of [fileId]. */
private fun ActualDatabase.holds(fileId: String): Boolean =
    try {
        ActualDirectBudget.storedFileId(this) == fileId
    } finally {
        close()
    }
