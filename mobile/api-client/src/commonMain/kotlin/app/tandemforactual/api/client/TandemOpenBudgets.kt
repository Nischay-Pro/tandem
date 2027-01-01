package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.SealedKey
import app.tandemforactual.data.store.budgetErasures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Opens the device's copy of a budget, downloading it from Actual the first time unless [download] is false. */
internal suspend fun TandemApiClient.budget(
    budgetId: String,
    password: String? = null,
    download: Boolean = true,
): ActualDirectBudget = withContext(Dispatchers.IO) { openBudget(budgetId, password, download) }

private suspend fun TandemApiClient.openBudget(
    budgetId: String,
    password: String?,
    download: Boolean,
): ActualDirectBudget =
    withBudgetKey(budgetId, password) { unlock ->
        openBudgets[budgetId]?.let { open ->
            if (password != null) budgetUnlocks[budgetId]?.let { unlock(it.info) }
            return@withBudgetKey open
        }
        val client = requireServer()
        if (signedInErasures != budgetErasures.value) throw TandemApiException("sign_in_required")
        val files = budgetFiles ?: throw TandemApiException("not_supported")
        client.scratchDirectory = files.scratchDirectory
        val budget =
            reopenStored(client, files, budgetId, unlock) ?: run {
                if (!download) throw TandemApiException(NO_DEVICE_COPY)
                val file = call { client.budgetFile(budgetId) }
                call {
                    ActualDirectBudget.download(
                        client,
                        file.fileId,
                        now,
                        newId,
                        expectedGroupId = budgetId,
                        unlock = { info -> unlock(info) },
                        scratchDirectory = files.scratchDirectory,
                        sealedCopy =
                            if (files.canSeal) {
                                {
                                    key,
                                    info,
                                    ->
                                    SealedKey(ActualDirectBudget.copyKey(key, budgetId), ActualDirectBudget.encodeKeyInfo(info))
                                }
                            } else {
                                null
                            },
                    ) { path, sealed -> files.installFile(budgetId, path, sealed) }
                }
            }
        budget.writeLock = writeLock
        openBudgets[budgetId] = budget
        budget.ruleChanged = { rule -> budgetRules.update { it + (budgetId to rule) } }
        budgetRules.update { it + (budgetId to budget.db.shortMonths) }
        openBudgetsChanged()
        budget
    }

/**
 * Opens the device's copy, or null when there's none to open. An encrypted budget's copy is kept encrypted under a
 * key derived from its Actual key.
 */
private suspend fun TandemApiClient.reopenStored(
    client: ActualServerClient,
    files: ActualBudgetFiles,
    budgetId: String,
    unlock: (ActualKeyInfo) -> ActualBudgetKey,
): ActualDirectBudget? {
    val stored = files.sealedKeyInfo(budgetId)
    return if (stored != null) reopenSealed(client, files, budgetId, stored, unlock) else reopenPlain(client, files, budgetId, unlock)
}

private suspend fun TandemApiClient.reopenSealed(
    client: ActualServerClient,
    files: ActualBudgetFiles,
    budgetId: String,
    stored: String,
    unlock: (ActualKeyInfo) -> ActualBudgetKey,
): ActualDirectBudget? {
    val info = ActualDirectBudget.decodeKeyInfo(stored)
    if (info == null) {
        setAsideUnreadable(files, budgetId, TandemApiException("encrypted_budget"))
        return null
    }
    // A wrong password stops here, before the copy is touched.
    val key = unlock(info)
    val copy = storedCopy(files, budgetId) { files.openSealed(budgetId, ActualDirectBudget.copyKey(key, budgetId)) }
    return copy?.let { reopen(client, it, budgetId, key) }
}

private suspend fun TandemApiClient.reopenPlain(
    client: ActualServerClient,
    files: ActualBudgetFiles,
    budgetId: String,
    unlock: (ActualKeyInfo) -> ActualBudgetKey,
): ActualDirectBudget? {
    val copy = storedCopy(files, budgetId) { files.open(budgetId) } ?: return null
    val info = ActualDirectBudget.storedKeyInfo(copy.db)
    val key = info?.let { runCatching { unlock(it) }.onFailure { copy.db.close() }.getOrThrow() }
    return reopen(client, copy, budgetId, key)
}

private suspend fun TandemApiClient.reopen(
    client: ActualServerClient,
    copy: StoredCopy,
    budgetId: String,
    key: ActualBudgetKey?,
): ActualDirectBudget = ActualDirectBudget.reopen(copy.db, client, copy.fileId, budgetId, now, newId, key)
