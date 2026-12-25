package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.actual.ActualDatabase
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
    val info = ActualDirectBudget.decodeKeyInfo(stored) ?: return null
    val key = unlock(info)
    val sealed = runCatching { files.openSealed(budgetId, ActualDirectBudget.copyKey(key, budgetId)) }.getOrNull()
    return sealed?.let(::readableOrClosed)?.let { reopen(client, files, it, budgetId, key) }
}

private suspend fun TandemApiClient.reopenPlain(
    client: ActualServerClient,
    files: ActualBudgetFiles,
    budgetId: String,
    unlock: (ActualKeyInfo) -> ActualBudgetKey,
): ActualDirectBudget? {
    val existing = files.open(budgetId) ?: return null
    val info = ActualDirectBudget.storedKeyInfo(existing)
    val key = info?.let { runCatching { unlock(it) }.onFailure { existing.close() }.getOrThrow() }
    return reopen(client, files, existing, budgetId, key)
}

private suspend fun TandemApiClient.reopen(
    client: ActualServerClient,
    files: ActualBudgetFiles,
    db: ActualDatabase,
    budgetId: String,
    key: ActualBudgetKey?,
): ActualDirectBudget? {
    val fileId = ActualDirectBudget.storedFileId(db)
    if (fileId == null) {
        db.close()
        files.remove(budgetId)
        return null
    }
    return ActualDirectBudget.reopen(db, client, fileId, budgetId, now, newId, key)
}

/** The device copy's database when it can still be read, otherwise closed and null. */
private fun readableOrClosed(db: ActualDatabase): ActualDatabase? =
    if (runCatching { db.first("SELECT count(*) AS tables FROM sqlite_master") }.isFailure) {
        runCatching { db.close() }
        null
    } else {
        db
    }
