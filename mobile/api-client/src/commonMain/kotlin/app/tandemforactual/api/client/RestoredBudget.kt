package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.SealedKey
import kotlin.uuid.Uuid
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** A budget made from a backup: [budgetId] is its sync group, the id Tandem opens it by. */
data class RestoredBudget(
    val budgetId: String,
    val name: String,
    val encrypted: Boolean,
)

/**
 * Uploads a backup's Actual database to the server as a new budget, as Actual's import does: it gets a new file id and
 * sync group, so the budget the backup came from is never touched, here or on the server. The copy is first cleared
 * of its sync history like Actual's `resetSync`. A backup of an end-to-end encrypted budget goes up encrypted under
 * the same key, which [budgetPassword] must open; otherwise nothing is uploaded. Until [onUpload] is called, cancelling
 * leaves nothing behind. The database file at [databasePath] is only read, so a wrong password can be tried again.
 */
suspend fun TandemApiClient.restoreBudgetAsNew(
    databasePath: String,
    metadataJson: String?,
    name: String,
    budgetPassword: String?,
    onUpload: () -> Unit = {},
): RestoredBudget =
    call {
        val server = requireServer()
        val files = budgetFiles ?: throw TandemApiException("not_supported")
        val (prepared, keyInfo) = prepareForUpload(files, databasePath)
        val key = keyInfo?.let { ActualUploadKey(keyWork.key(it, budgetPassword), it.salt.orEmpty(), it.test.orEmpty()) }
        onUpload()
        currentCoroutineContext().ensureActive()
        val uploaded = server.uploadBudget(null, name, prepared, restoredMetadata(metadataJson), key, newId)
        RestoredBudget(uploaded.groupId, name, key != null)
    }

/** [restoreBudgetAsNew] for a database in memory, which is written to a file first. */
suspend fun TandemApiClient.restoreBudgetAsNew(
    database: ByteArray,
    metadataJson: String?,
    name: String,
    budgetPassword: String?,
    onUpload: () -> Unit = {},
): RestoredBudget {
    val directory =
        call {
            requireServer()
            budgetFiles?.scratchDirectory ?: throw TandemApiException("not_supported")
        }
    val path = Path(directory, "restore-${newId()}.sqlite")
    try {
        budgetWork({ TandemApiException("backup_unreadable", cause = it) }) {
            SystemFileSystem.createDirectories(Path(directory))
            SystemFileSystem.sink(path).buffered().use { it.write(database) }
        }
        return restoreBudgetAsNew(path.toString(), metadataJson, name, budgetPassword, onUpload)
    } finally {
        deleteAll(path.toString())
    }
}

/** The backup's database with Actual's sync history, caches and Tandem's own tables removed, and its key details. */
private suspend fun TandemApiClient.prepareForUpload(
    files: ActualBudgetFiles,
    databasePath: String,
): Pair<ByteArray, ActualKeyInfo?> {
    val scratch = "restore-${newId()}"
    val copy = Path(files.scratchDirectory, "$scratch.sqlite")
    try {
        return budgetWork({ TandemApiException("backup_unreadable", cause = it) }) {
            SystemFileSystem.createDirectories(Path(files.scratchDirectory))
            SystemFileSystem.source(Path(databasePath)).buffered().use { source ->
                SystemFileSystem.sink(copy).buffered().use { it.transferFrom(source) }
            }
            preparedScratchCopy(files, scratch, copy.toString())
        }
    } finally {
        files.remove(scratch)
        deleteFile(copy)
    }
}

private fun preparedScratchCopy(
    files: ActualBudgetFiles,
    scratch: String,
    copy: String,
): Pair<ByteArray, ActualKeyInfo?> {
    val sealed = if (files.canSeal) SealedKey(Uuid.random().toByteArray() + Uuid.random().toByteArray(), "{}") else null
    val db = files.installFile(scratch, copy, sealed)
    try {
        val keyInfo = ActualDirectBudget.storedKeyInfo(db)
        clearSyncHistory(db)
        return files.snapshot(scratch) { files.exportPlain(scratch, db, it) } to keyInfo
    } finally {
        db.close()
    }
}

/** Actual's `resetSync` cleanup and the cache its import empties, then Tandem's tables, which only a device copy has. */
internal fun clearSyncHistory(db: ActualDatabase) {
    val tables = db.query("SELECT name FROM sqlite_master WHERE type = 'table'").map { it["name"] as String }.toSet()
    db.transaction {
        CLEARED_TABLES.filter(tables::contains).forEach { db.execute("DELETE FROM $it") }
        TOMBSTONED_TABLES.filter(tables::contains).forEach { db.execute("DELETE FROM $it WHERE tombstone = 1") }
        tables.filter { it.startsWith("tandem_") }.forEach {
            val quoted = it.replace("\"", "\"\"")
            db.execute("""DROP TABLE "$quoted"""")
        }
    }
}

/** The backup's metadata without the ids that tied it to its old budget and server file. */
internal fun restoredMetadata(metadataJson: String?): String? {
    val metadata = metadataJson?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return null
    return JsonObject(metadata - STALE_METADATA).toString()
}

private val CLEARED_TABLES = listOf("messages_crdt", "messages_clock", "messages_pending", "kvcache", "kvcache_key")
private val TOMBSTONED_TABLES =
    listOf("transactions", "accounts", "payees", "categories", "category_groups", "schedules", "rules")
private val STALE_METADATA = setOf("id", "cloudFileId", "groupId", "encryptKeyId", "lastUploaded", "lastSyncedTimestamp", "resetClock")
