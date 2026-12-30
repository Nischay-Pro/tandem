package app.tandemforactual.api.client

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The budget the server lists now for the Actual file [budgetId]'s copy holds, which keeps its id through a sync reset.
 * Null when the copy can't say or the server lists no other. Ask before the copy is removed.
 */
suspend fun TandemApiClient.successorOf(budgetId: String): BudgetCatalogItem? {
    val fileId = deviceFileId(budgetId) ?: return null
    val files = sessionMutex.withLock { requireServer().let { server -> call { server.listFiles() } } }
    val file = files.firstOrNull { !it.deleted && it.fileId == fileId } ?: return null
    val groupId = file.groupId?.takeUnless { it.isBlank() || it == budgetId } ?: return null
    return BudgetCatalogItem(groupId, file.name, file.encryptKeyId != null)
}

private suspend fun TandemApiClient.deviceFileId(budgetId: String): String? =
    withContext(Dispatchers.IO) {
        budgetMutex.withLock {
            openBudgets[budgetId]?.fileId
                ?: budgetFiles?.takeIf { it.sealedKeyInfo(budgetId) == null }?.open(budgetId)?.let { db ->
                    try {
                        ActualDirectBudget.storedFileId(db)
                    } finally {
                        db.close()
                    }
                }
        }
    }
