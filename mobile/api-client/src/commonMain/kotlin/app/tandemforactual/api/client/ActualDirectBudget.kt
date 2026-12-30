package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEditLog
import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualStoreGuard
import app.tandemforactual.data.actual.ActualSyncEngine
import app.tandemforactual.data.actual.ActualSyncResult
import app.tandemforactual.data.actual.ActualTransactionOperations
import app.tandemforactual.data.actual.ActualWriter
import app.tandemforactual.data.actual.EditOnce
import app.tandemforactual.data.actual.MessageArrivals
import app.tandemforactual.data.actual.ShortMonths
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.actual.ZipFormatException
import app.tandemforactual.data.actual.loggedAfter
import app.tandemforactual.data.database.SealedKey
import app.tandemforactual.data.planning.BudgetBackupFile
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.data.store.noteBudgetErasure
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.data.store.requireWritable
import app.tandemforactual.data.store.serverReasonFor
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Owns one local budget connection and serializes edits with CRDT synchronization. */
class ActualDirectBudget private constructor(
    internal val db: ActualDatabase,
    internal val server: ActualServerClient,
    internal val fileId: String,
    val groupId: String,
    now: () -> Long,
    newId: () -> String,
    downloaded: Boolean,
    key: ActualBudgetKey?,
) {
    private val erasures = budgetErasures.value
    internal val keySecret: ByteArray? = key?.secret
    internal val keyId: String? = key?.keyId

    /** While locked, syncs only download and every edit is refused, so nothing reaches Actual from this device. */
    internal var writeLock: WriteLock = UnlockedWriteLock

    internal var served: String? = null

    internal val bankFailures = mutableMapOf<String, Pair<String, String>>()

    init {
        if (downloaded) {
            db.transaction {
                db.execute(
                    "CREATE TABLE tandem_direct_sync " +
                        "(id INTEGER PRIMARY KEY, file_id TEXT NOT NULL, group_id TEXT NOT NULL, timestamp TEXT, confirmed INTEGER)",
                )
                db.execute("INSERT INTO tandem_direct_sync (id, file_id, group_id) VALUES (1, ?, ?)", fileId, groupId)
                ActualMessageStore(db).let { it.resetNode(it.loadClock()) }
            }
        } else {
            val identity = db.first("SELECT file_id, group_id FROM tandem_direct_sync WHERE id = 1")
            require(identity != null && identity["file_id"] == fileId && identity["group_id"] == groupId) {
                "The local Actual database belongs to another budget or sync group."
            }
            addConfirmedColumn(db)
            runCatching { ActualMessageStore(db).replayPending() }
        }
    }

    private val store = ActualMessageStore(db)
    private val arrivals = MessageArrivals(db)
    internal val clock = store.loadClock()
    internal val cacheGeneration = "actual:${clock.clock.timestamp.node}"
    private val syncEngine =
        ActualSyncEngine(
            store,
            server::sync,
            groupId,
            fileId,
            cipher = key,
            guard =
                object : ActualStoreGuard {
                    override suspend fun <T> locked(block: suspend () -> T): T =
                        this@ActualDirectBudget.locked { block().also { arrivals.note(now()) } }
                },
            now = now,
        )
    internal val reader = ActualBudgetReader(db) { server.knownRelease }
    internal val writer = ActualWriter(store, clock, now, newId)
    internal val operations = ActualTransactionOperations(writer)

    /** Told whenever this budget's short-month rule is set, so the screens follow it without waiting for the budget's lock. */
    internal var ruleChanged: (ShortMonths?) -> Unit = {}
    private val editLog = ActualBudgetEditLog(writer)

    /** Syncs with Actual, letting reads and edits use the budget while it waits on the server. */
    suspend fun sync() = synchronize()

    /** Holds the budget only between network calls, unless the caller already holds it for an edit. */
    internal suspend fun synchronize(): ActualSyncResult {
        learnRelease()
        val lastSyncedTimestamp =
            locked { db.first("SELECT timestamp FROM tandem_direct_sync WHERE id = 1")?.get("timestamp") as String? }
        writeLock.serverReasonFor(groupId)?.let { throw BudgetReadOnlyException(it) }
        val result = syncEngine.fullSync(clock, lastSyncedTimestamp, receiveOnly = writeLock.reasonFor(groupId) != null)
        locked {
            db.execute("UPDATE tandem_direct_sync SET timestamp = ? WHERE id = 1", result.lastSyncedTimestamp)
            result.confirmedThrough?.let {
                db.execute("UPDATE tandem_direct_sync SET confirmed = max(coalesce(confirmed, 0), ?) WHERE id = 1", it)
            }
        }
        return result
    }

    /** Runs Actual's schedule service once a day after a successful sync, then uploads anything it changed. */
    private suspend fun runSchedules(today: String) {
        if (runSchedulesLocally(today)) synchronize()
    }

    /** Actual's `advanceSchedulesAfterSync`: false when today's run already happened and nothing was saved since. */
    internal fun runSchedulesLocally(today: String): Boolean {
        db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
        if (db.first("SELECT value FROM tandem_prefs WHERE id = 'lastScheduleRun'")?.get("value") == today) return false
        ActualBudgetEdits(writer, { today }).schedules.runService(syncSuccess = true)
        if (db.shortMonths != null) db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES ('lastScheduleRun', ?)", today)
        return true
    }

    /**
     * Applies a budget edit against freshly synced state, then uploads it, as the gateway's maintenance routes did. An
     * edit sent again with [once]'s operation id returns its first outcome without editing again. When the budget was
     * replaced on the server, an edit with an operation id fails even once applied here, since Actual never gets it.
     * Inside [madeAt], it's rolled back when it would replace what another device changed since the edit was made.
     */
    suspend fun <T> edit(
        today: String,
        once: EditOnce<T>?,
        block: (ActualBudgetEdits) -> T,
    ): T =
        locked {
            writeLock.requireWritable(groupId)
            val applied = once?.let { editLog.find(it.operationId) }
            if (once != null && applied != null) {
                syncWhenPossible(failIfReplaced = true)
                return@locked once.decode(applied)
            }
            synchronize()
            runSchedules(today)
            val made = currentCoroutineContext()[EditMadeAt]?.let { arrivals.momentOf(it.epochMillis) }
            val result = editLog.applyOnce(once, made) { block(ActualBudgetEdits(writer, { today }, release = { releaseForEdits })) }
            runSchedulesLocally(today)
            syncWhenPossible(failIfReplaced = once != null)
            result
        }

    /**
     * Whether this copy applied the budget edit sent as [operationId] at [sentAt]. Null when it doesn't have it but was
     * downloaded since, as the copy that sent it may have.
     */
    internal suspend fun editApplied(
        operationId: String,
        sentAt: Long,
    ): Boolean? =
        locked {
            when {
                editLog.find(operationId) != null -> true
                db.downloadedAt() >= sentAt -> null
                else -> false
            }
        }

    /**
     * Changes this device saved to its copy that haven't reached Actual: its own messages logged after the last one a
     * sync confirmed. A read-only sync moves the saved timestamp past changes still waiting, so timestamps can't tell.
     */
    internal suspend fun unsentChanges(): Int =
        locked {
            db.loggedAfter(db.confirmedThrough() ?: 0L, deviceNode)
        }

    /**
     * Syncs, carrying on with the device's copy when Actual can't be reached. An edit already saved stays in the local
     * log and goes up with the next sync, so it still counts as made and isn't repeated by a retry. With
     * [failIfReplaced], a server that replaced or no longer has the budget still fails it, as no later sync can work.
     */
    internal suspend fun syncWhenPossible(failIfReplaced: Boolean = false) {
        try {
            synchronize()
        } catch (error: kotlin.coroutines.cancellation.CancellationException) {
            throw error
        } catch (error: ActualServerException) {
            if (failIfReplaced && error.reason in REPLACED_BUDGET_REASONS) throw error
        } catch (_: Exception) {
        }
    }

    val deviceNode: String get() = clock.clock.timestamp.node

    suspend fun close() = locked { db.close() }

    internal fun closeNow() = db.close()

    companion object {
        /**
         * [install] opens a new local database from the downloaded SQLite file, which it moves into place; the budget's
         * download and its unpacked database live in [scratchDirectory] files, deleted however this ends. Keep it separate
         * from any existing budget until the initial sync succeeds. Persist [groupId] with the installed database for
         * [reopen].
         */
        suspend fun download(
            server: ActualServerClient,
            fileId: String,
            now: () -> Long,
            newId: () -> String,
            expectedGroupId: String?,
            unlock: suspend (ActualKeyInfo) -> ActualBudgetKey,
            scratchDirectory: String,
            sealedCopy: ((ActualBudgetKey, ActualKeyInfo) -> SealedKey)? = null,
            install: (path: String, sealed: SealedKey?) -> ActualDatabase,
        ): ActualDirectBudget {
            val info = server.fileInfo(fileId)
            val groupId = checkedGroupId(info.groupId, expectedGroupId)
            val keyInfo = info.encryptMeta?.let { server.keyInfo(fileId) }
            val key = keyInfo?.let { unlock(it) }
            val archive = "$scratchDirectory/download-${newId()}"
            val database = "$scratchDirectory/download-${newId()}.sqlite"
            try {
                server.download(fileId, archive)
                if (key != null) storage { key.decryptFile(archive, archive, checkNotNull(info.encryptMeta)) }
                unpackDatabase(archive, database)
                val db = storage { install(database, if (key != null && sealedCopy != null) sealedCopy(key, keyInfo) else null) }
                if (keyInfo != null) saveKeyInfo(db, keyInfo)
                db.saveDownloadedAt(now())
                return open(db, server, fileId, groupId, now, newId, downloaded = true, key)
            } finally {
                deleteAll(archive, database)
            }
        }

        /** Writes the database inside the downloaded archive to [database], a few kilobytes at a time. */
        private suspend fun unpackDatabase(
            archive: String,
            database: String,
        ) {
            val running = currentCoroutineContext()
            var found = false
            try {
                storage {
                    ZipArchive.extract(archive, checkpoint = { running.ensureActive() }) { name ->
                        if (name == BudgetBackupFile.DATABASE) {
                            found = true
                            SystemFileSystem.sink(Path(database)).buffered()
                        } else {
                            null
                        }
                    }
                }
            } catch (error: ZipFormatException) {
                throw ActualServerException("invalid-budget-archive", cause = error)
            }
            val empty = (SystemFileSystem.metadataOrNull(Path(database))?.size ?: 0L) == 0L
            if (!found || empty) throw ActualServerException("invalid-budget-archive")
        }

        /** The key of an encrypted budget's device copy, bound to the budget and derived from its Actual key. */
        internal fun copyKey(
            key: ActualBudgetKey,
            budgetId: String,
        ): ByteArray = PlanningKeys.hkdf(key.secret, ByteArray(0), "tandem-budget-copy/v1|$budgetId".encodeToByteArray())

        internal fun encodeKeyInfo(info: ActualKeyInfo): String =
            buildJsonObject {
                put("id", info.id)
                put("salt", info.salt)
                put("test", info.test)
            }.toString()

        internal fun decodeKeyInfo(value: String): ActualKeyInfo? =
            runCatching {
                val root = Json.parseToJsonElement(value).jsonObject

                fun text(name: String) = root[name]?.jsonPrimitive?.contentOrNull
                ActualKeyInfo(text("id"), text("salt"), text("test"))
            }.getOrNull()?.takeIf { it.id != null }

        /** The key Actual encrypted this budget with, saved without the password or the derived key. */
        fun storedKeyInfo(db: ActualDatabase): ActualKeyInfo? =
            runCatching {
                db.query("SELECT id, value FROM tandem_prefs WHERE id IN ('keyId', 'keySalt', 'keyTest')").associate {
                    it["id"] as String to
                        it["value"] as String?
                }
            }.getOrNull()?.takeIf { it["keyId"] != null }?.let { ActualKeyInfo(it["keyId"], it["keySalt"], it["keyTest"]) }

        private fun saveKeyInfo(
            db: ActualDatabase,
            info: ActualKeyInfo,
        ) {
            db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
            listOf("keyId" to info.id, "keySalt" to info.salt, "keyTest" to info.test).forEach { (id, value) ->
                db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES (?, ?)", id, value)
            }
        }

        /**
         * The Actual file id saved with a downloaded budget. It is written last, so null means the download never
         * finished (or Tandem didn't make this database) and the copy should be downloaded again.
         */
        fun storedFileId(db: ActualDatabase): String? =
            runCatching { db.first("SELECT file_id FROM tandem_direct_sync WHERE id = 1")?.get("file_id") as String? }.getOrNull()

        /** Uses the saved sync group so a reset is detected by Actual on the next sync. */
        fun reopen(
            db: ActualDatabase,
            server: ActualServerClient,
            fileId: String,
            groupId: String,
            now: () -> Long,
            newId: () -> String,
            key: ActualBudgetKey?,
        ): ActualDirectBudget = open(db, server, fileId, groupId, now, newId, downloaded = false, key)

        private fun open(
            db: ActualDatabase,
            server: ActualServerClient,
            fileId: String,
            groupId: String,
            now: () -> Long,
            newId: () -> String,
            downloaded: Boolean,
            key: ActualBudgetKey?,
        ): ActualDirectBudget {
            var opened = false
            try {
                return ActualDirectBudget(db, server, fileId, groupId, now, newId, downloaded, key).also { opened = true }
            } finally {
                if (!opened) runCatching { db.close() }
            }
        }
    }

    /**
     * Background sync can open a second copy of this budget, so copies share one lock and reload the saved clock. A
     * block already holding the lock runs straight away, so an edit can sync without letting go of the budget.
     */
    internal suspend fun <T> locked(block: suspend () -> T): T {
        if (currentCoroutineContext()[ProcessLockHeld] != null) return block()
        return withContext(Dispatchers.IO) {
            processLock.withLock {
                withContext(ProcessLockHeld()) {
                    if (erasures != budgetErasures.value) throw ActualServerException("budget-unavailable")
                    store.reload(clock)
                    followRelease()
                    block()
                }
            }
        }
    }
}

private val processLock = Mutex()

/** Runs [erase] while no budget is being read or written, after which none opened before can be. */
internal suspend fun <T> withoutBudgetsInUse(erase: () -> T): T =
    processLock.withLock {
        noteBudgetErasure()
        erase()
    }

/** The last row of the message log a sync confirmed Actual has, or null when none has since the copy or this check was new. */
internal fun ActualDatabase.confirmedThrough(): Long? =
    if (hasConfirmedColumn()) first("SELECT confirmed FROM tandem_direct_sync WHERE id = 1")?.get("confirmed") as Long? else null

internal data class DirectProjection(
    val cursor: String,
    val displaySettings: BudgetDisplaySettings,
    val state: String,
    /** Names the refresh that staged this projection; only that refresh may read the stage. */
    val token: String,
)

private class ProcessLockHeld : AbstractCoroutineContextElement(ProcessLockHeld) {
    companion object Key : CoroutineContext.Key<ProcessLockHeld>
}

private fun checkedGroupId(
    groupId: String?,
    expectedGroupId: String?,
): String {
    if (groupId == null) throw ActualServerException("missing-group-id")
    if (expectedGroupId != null && groupId != expectedGroupId) throw ActualServerException(FILE_HAS_RESET)
    return groupId
}

/** Copies saved before this column existed start without a value, so all their own changes count until a sync confirms them. */
private fun addConfirmedColumn(db: ActualDatabase) {
    if (db.hasConfirmedColumn()) return
    db.transaction { if (!db.hasConfirmedColumn()) db.execute("ALTER TABLE tandem_direct_sync ADD COLUMN confirmed INTEGER") }
}

private fun ActualDatabase.hasConfirmedColumn() = query("PRAGMA table_info(tandem_direct_sync)").any { it["name"] == "confirmed" }

private fun ActualDatabase.saveDownloadedAt(at: Long) {
    execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
    execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES ('downloadedAt', ?)", at.toString())
}

private fun ActualDatabase.downloadedAt(): Long =
    (first("SELECT value FROM tandem_prefs WHERE id = 'downloadedAt'")?.get("value") as String?)?.toLong() ?: 0L
