package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualKeyCheck
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.store.budgetErasures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.withLock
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
    budgetMutex.withLock {
        openBudgets[budgetId]?.let { open ->
            if (password != null) budgetUnlocks[budgetId]?.let { unlock(budgetId, it.info, password) }
            return@withLock open
        }
        val client = requireServer()
        if (signedInErasures != budgetErasures.value) throw TandemApiException("sign_in_required")
        val files = budgetFiles ?: throw TandemApiException("not_supported")
        val budget =
            reopenStored(client, files, budgetId, password) ?: run {
                if (!download) throw TandemApiException("no_device_copy")
                val file = call { client.budgetFile(budgetId) }
                call {
                    ActualDirectBudget.download(
                        client,
                        file.fileId,
                        now,
                        newId,
                        expectedGroupId = budgetId,
                        unlock = { info -> unlock(budgetId, info, password) },
                        installSealed =
                            if (files.canSeal) {
                                { bytes, key, info ->
                                    files.installSealed(
                                        budgetId,
                                        bytes,
                                        ActualDirectBudget.copyKey(key, budgetId),
                                        ActualDirectBudget.encodeKeyInfo(info),
                                    )
                                }
                            } else {
                                null
                            },
                    ) { files.install(budgetId, it) }
                }
            }
        budget.writeLock = writeLock
        openBudgets[budgetId] = budget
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
    password: String?,
): ActualDirectBudget? {
    val stored = files.sealedKeyInfo(budgetId)
    return if (stored != null) reopenSealed(client, files, budgetId, stored, password) else reopenPlain(client, files, budgetId, password)
}

private suspend fun TandemApiClient.reopenSealed(
    client: ActualServerClient,
    files: ActualBudgetFiles,
    budgetId: String,
    stored: String,
    password: String?,
): ActualDirectBudget? {
    val info = ActualDirectBudget.decodeKeyInfo(stored) ?: return null
    val key = unlock(budgetId, info, password)
    val sealed = runCatching { files.openSealed(budgetId, ActualDirectBudget.copyKey(key, budgetId)) }.getOrNull()
    return sealed?.let(::readableOrClosed)?.let { reopen(client, files, it, budgetId, key) }
}

private suspend fun TandemApiClient.reopenPlain(
    client: ActualServerClient,
    files: ActualBudgetFiles,
    budgetId: String,
    password: String?,
): ActualDirectBudget? {
    val existing = files.open(budgetId) ?: return null
    val info = ActualDirectBudget.storedKeyInfo(existing)
    val key = info?.let { runCatching { unlock(budgetId, it, password) }.onFailure { existing.close() }.getOrThrow() }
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

/** Derives the budget key from its password, the way it was made, and checks it against Actual's test message. */
internal fun ActualKeyInfo.unlock(password: String?): ActualBudgetKey {
    val (keyId, check) = keyCheck()
    if (password.isNullOrEmpty()) throw TandemApiException("budget_password_required")
    return check.unlock(keyId, password) ?: throw TandemApiException(BUDGET_PASSWORD_INCORRECT)
}

private fun ActualKeyInfo.keyCheck(): Pair<String, ActualKeyCheck> {
    val keyId = id
    val message = test
    if (keyId == null || message == null) throw TandemApiException(BUDGET_KEY_INCOMPLETE_ERROR)
    return keyId to (ActualKeyCheck.parse(message, salt.orEmpty()) ?: throw TandemApiException(BUDGET_KEY_UNSUPPORTED_ERROR))
}
