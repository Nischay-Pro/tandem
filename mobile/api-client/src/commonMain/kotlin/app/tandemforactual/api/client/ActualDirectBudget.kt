package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBankSync
import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualCardPayments
import app.tandemforactual.data.actual.ActualChangeHistory
import app.tandemforactual.data.actual.ActualDataHealth
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualEditException
import app.tandemforactual.data.actual.ActualImport
import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.ActualRuleDiagnostics
import app.tandemforactual.data.actual.ActualRuleEngine
import app.tandemforactual.data.actual.ActualSignCheck
import app.tandemforactual.data.actual.ActualStoreGuard
import app.tandemforactual.data.actual.ActualSyncEngine
import app.tandemforactual.data.actual.ActualSyncResult
import app.tandemforactual.data.actual.ActualTransactionOperations
import app.tandemforactual.data.actual.ActualWriter
import app.tandemforactual.data.actual.CardPaymentMatches
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.DiscoveredSchedule
import app.tandemforactual.data.actual.GoalTemplateEngine
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.actual.LedgerTransaction
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.actual.OperationOutcome
import app.tandemforactual.data.actual.RuleFinding
import app.tandemforactual.data.actual.SignCheckFinding
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.actual.UnsupportedRuleException
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.actual.discoverSchedules as findSchedules
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.data.store.BudgetSyncProtocolException
import app.tandemforactual.data.store.RemoteBudgetSnapshot
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.bulkGroupOf
import app.tandemforactual.data.store.isLocked
import app.tandemforactual.data.store.requireWritable
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Owns one local budget connection and serializes edits with CRDT synchronization. */
class ActualDirectBudget private constructor(
    private val db: ActualDatabase,
    private val server: ActualServerClient,
    private val fileId: String,
    val groupId: String,
    now: () -> Long,
    newId: () -> String,
    downloaded: Boolean,
    key: ActualBudgetKey?,
) {
    internal val keySecret: ByteArray? = key?.secret
    internal val keyId: String? = key?.keyId

    /** While locked, syncs only download and every edit is refused, so nothing reaches Actual from this device. */
    internal var writeLock: WriteLock = UnlockedWriteLock

    init {
        if (downloaded) {
            db.transaction {
                db.execute(
                    "CREATE TABLE tandem_direct_sync " +
                        "(id INTEGER PRIMARY KEY, file_id TEXT NOT NULL, group_id TEXT NOT NULL, timestamp TEXT)",
                )
                db.execute("INSERT INTO tandem_direct_sync (id, file_id, group_id) VALUES (1, ?, ?)", fileId, groupId)
                ActualMessageStore(db).let { it.resetNode(it.loadClock()) }
            }
        } else {
            val identity = db.first("SELECT file_id, group_id FROM tandem_direct_sync WHERE id = 1")
            require(identity != null && identity["file_id"] == fileId && identity["group_id"] == groupId) {
                "The local Actual database belongs to another budget or sync group."
            }
            runCatching { ActualMessageStore(db).replayPending() }
        }
    }

    private val store = ActualMessageStore(db)
    private val clock = store.loadClock()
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
                    override suspend fun <T> locked(block: suspend () -> T): T = this@ActualDirectBudget.locked(block)
                },
            now = now,
        )
    private val reader = ActualBudgetReader(db) { server.knownRelease }
    private val writer = ActualWriter(store, clock, now, newId)
    private val operations = ActualTransactionOperations(writer)

    /** Syncs with Actual, letting reads and edits use the budget while it waits on the server. */
    suspend fun sync() = synchronize()

    /** Holds the budget only between network calls, unless the caller already holds it for an edit. */
    private suspend fun synchronize(): ActualSyncResult {
        val lastSyncedTimestamp =
            locked { db.first("SELECT timestamp FROM tandem_direct_sync WHERE id = 1")?.get("timestamp") as String? }
        val result = syncEngine.fullSync(clock, lastSyncedTimestamp, receiveOnly = writeLock.isLocked())
        locked { db.execute("UPDATE tandem_direct_sync SET timestamp = ? WHERE id = 1", result.lastSyncedTimestamp) }
        return result
    }

    /** Runs Actual's schedule service once a day after a successful sync, then uploads anything it changed. */
    private suspend fun runSchedules(today: String) {
        if (runSchedulesLocally(today)) synchronize()
    }

    /** Actual's `advanceSchedulesAfterSync`: false when today's run already happened and nothing was saved since. */
    private fun runSchedulesLocally(today: String): Boolean {
        db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
        if (db.first("SELECT value FROM tandem_prefs WHERE id = 'lastScheduleRun'")?.get("value") == today) return false
        ActualBudgetEdits(writer, { today }).schedules.runService(syncSuccess = true)
        db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES ('lastScheduleRun', ?)", today)
        return true
    }

    /** Builds the mobile cache projection at the same checkpoint as the completed CRDT sync. */
    suspend fun refreshProjection(today: String): RemoteBudgetSnapshot = checkNotNull(refreshProjection(today, null)).snapshot

    /**
     * Syncs, then projects the budget as of the local clock. Returns null when the projection last served at
     * [servedCursor] is still current: the clock, day and Actual release all match, so nothing could have changed.
     */
    internal suspend fun refreshProjection(
        today: String,
        servedCursor: String?,
    ): DirectProjection? {
        synchronize()
        if (!writeLock.isLocked() && locked { runSchedulesLocally(today) }) synchronize()
        return locked {
            val timestamp = clock.clock.timestamp.toString()
            val state = "$timestamp|$today|${server.knownRelease}"
            val current = servedCursor != null && served == "$servedCursor|$state" && storedCursor() == servedCursor
            if (current) {
                null
            } else {
                DirectProjection(BudgetSyncJson.projectDirectSnapshot(reader.read(today), groupId, cacheGeneration, timestamp), state)
            }
        }
    }

    private var served: String? = null

    suspend fun snapshot(today: String) = locked { reader.read(today) }

    private fun storedCursor(): String? {
        ensureProjectionTables()
        return db.first("SELECT value FROM tandem_prefs WHERE id = 'projectionCursor'")?.get("value") as String?
    }

    /** The revisions last served to the mobile cache, so a refresh can send only what changed. */
    internal suspend fun servedProjection(): Pair<String?, Map<Pair<String, String>, String>> = locked { storedCursor() to servedRows() }

    private fun servedRows(): Map<Pair<String, String>, String> =
        db.query("SELECT type, id, revision FROM tandem_projection").associate {
            (it["type"] as String to it["id"] as String) to
                it["revision"] as String
        }

    /** Records what the cache now holds, writing only the rows whose revision changed. */
    internal suspend fun saveServedProjection(
        cursor: String,
        state: String,
        records: Map<Pair<String, String>, String>,
    ) = locked {
        ensureProjectionTables()
        val previous = servedRows()
        db.transaction {
            previous.keys.filter { it !in records }.forEach { (type, id) ->
                db.execute("DELETE FROM tandem_projection WHERE type = ? AND id = ?", type, id)
            }
            records.filter { (key, revision) -> previous[key] != revision }.forEach { (key, revision) ->
                db.execute(
                    "INSERT OR REPLACE INTO tandem_projection (type, id, revision) VALUES (?, ?, ?)",
                    key.first,
                    key.second,
                    revision,
                )
            }
            db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES ('projectionCursor', ?)", cursor)
        }
        served = "$cursor|$state"
    }

    private fun ensureProjectionTables() {
        db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
        db.execute(
            "CREATE TABLE IF NOT EXISTS tandem_projection " +
                "(type TEXT NOT NULL, id TEXT NOT NULL, revision TEXT NOT NULL, PRIMARY KEY (type, id))",
        )
    }

    suspend fun transactionRecord(id: String) = locked { reader.transactionRecord(id) }

    /** Downloads each bank-linked account through the Actual server and reconciles it, as Actual's bank sync does. */
    suspend fun bankSync(
        today: String,
        flipped: Set<String> = emptySet(),
    ): Int {
        writeLock.requireWritable()
        sync()
        val accounts = locked { ActualBankSync(writer) { today }.linkedAccounts() }
        var changed = 0
        var firstFailure: ActualServerException? = null
        var ruleFailure: UnsupportedRuleException? = null
        for (account in accounts) {
            val download =
                try {
                    server.bankTransactions(account, fileId).also { locked { bankFailures.remove(account.id) } }
                } catch (error: ActualServerException) {
                    if (!error.reason.startsWith("bank-sync-")) throw error
                    locked { bankFailures[account.id] = account.providerAccountId to error.reason.removePrefix("bank-sync-") }
                    firstFailure = firstFailure ?: error
                    continue
                }
            locked {
                val failure =
                    bankApplyFailure {
                        val result = ActualBankSync(writer, flipped) { today }.apply(account, download)
                        changed += result.added.size + result.updated.size
                    }
                when (failure) {
                    null -> {
                        Unit
                    }

                    is UnsupportedRuleException -> {
                        ruleFailure = ruleFailure ?: failure
                    }

                    else -> {
                        bankFailures[account.id] = account.providerAccountId to UNREADABLE_TRANSACTION
                        firstFailure = firstFailure ?: ActualServerException("bank-sync-$UNREADABLE_TRANSACTION", cause = failure)
                    }
                }
            }
        }
        sync()
        (firstFailure ?: ruleFailure)?.let { throw it }
        return changed
    }

    private val bankFailures = mutableMapOf<String, Pair<String, String>>()

    suspend fun bankSyncInterval(today: String): Int = locked { ActualBankSync(writer) { today }.syncIntervalMinutes() }

    suspend fun reviewsNewBankTransactions(today: String): Boolean = locked { ActualBankSync(writer) { today }.reviewsNewTransactions() }

    suspend fun automaticBankSyncDue(
        today: String,
        now: Long,
        lastAutomaticRun: Long?,
    ): Boolean = locked { ActualBankSync(writer) { today }.automaticSyncDue(now, lastAutomaticRun) }

    /** Which of these statement ids the account already holds, so an import can say how many rows are new. */
    suspend fun importedIds(
        accountId: String,
        ids: List<String>,
    ): Set<String> =
        locked {
            ids.chunked(QUERY_CHUNK).flatMapTo(HashSet()) { chunk ->
                db
                    .query(
                        "SELECT imported_id FROM v_transactions WHERE account = ? AND imported_id IN (${chunk.joinToString { "?" }})",
                        accountId,
                        *chunk.toTypedArray(),
                    ).map { it["imported_id"] as String }
            }
        }

    suspend fun ledger(
        accountId: String,
        from: String,
        to: String,
    ): List<LedgerTransaction> = locked { ActualImport(writer).ledger(accountId, from, to) }

    suspend fun cardPaymentMatches(
        cardId: String,
        fundingId: String,
        amount: Long,
        date: String,
    ): CardPaymentMatches = locked { ActualCardPayments(writer).matches(cardId, fundingId, amount, date) }

    suspend fun signCheck(
        accountId: String,
        isCard: Boolean,
        today: String,
    ): SignCheckFinding? = locked { ActualSignCheck(writer) { today }.check(accountId, isCard) }

    suspend fun signChecks(
        accounts: Map<String, Boolean>,
        today: String,
    ): List<SignCheckFinding> = locked { ActualSignCheck(writer) { today }.checkAll(accounts) }

    suspend fun dismissSignCheck(
        accountId: String,
        through: String,
        today: String,
    ) = locked { ActualSignCheck(writer) { today }.dismiss(accountId, through) }

    suspend fun fileImportFlip(
        accountId: String,
        fileType: String,
        today: String,
    ): Boolean = locked { ActualSignCheck(writer) { today }.fileFlip(accountId, fileType) }

    val deviceNode: String get() = clock.clock.timestamp.node

    suspend fun linkedAccounts(today: String): List<LinkedAccount> =
        locked {
            ActualBankSync(writer) { today }.linkedAccounts().map { linked ->
                linked.copy(failure = bankFailures[linked.id]?.takeIf { it.first == linked.providerAccountId }?.second)
            }
        }

    suspend fun exportCsv(
        from: String,
        to: String,
    ): String = locked { reader.exportCsv(from, to) }

    suspend fun accountMovements(accountId: String): List<AccountMovement> = locked { reader.accountMovements(accountId) }

    suspend fun accountStartDate(accountId: String): String? = locked { reader.accountStartDate(accountId) }

    suspend fun taggedPayments(
        tag: String,
        fromDate: String,
    ): List<TaggedPayment> = locked { reader.taggedPayments(tag, fromDate) }

    suspend fun discoverSchedules(today: String): List<DiscoveredSchedule> = locked { findSchedules(db, today) }

    suspend fun previewRule(rule: JsonObject): List<HealthRow> =
        locked { ActualDataHealth(db).rows(ActualRuleEngine(db) { error("A preview never creates payees") }.preview(rule)) }

    suspend fun <T> goalTemplates(
        today: String,
        release: ActualRelease,
        block: (GoalTemplateEngine) -> T,
    ): T = locked { block(GoalTemplateEngine(db, today, release)) }

    suspend fun dataHealth(today: String): List<HealthIssue> {
        syncWhenPossible()
        return locked { ActualDataHealth(db).check(today) }
    }

    suspend fun ruleDiagnostics(): List<RuleFinding> = locked { ActualRuleDiagnostics(db).check() }

    suspend fun changeHistory(limit: Int): List<ChangeSet> {
        syncWhenPossible()
        return locked { ActualChangeHistory(writer).recent(limit) }
    }

    /** Reverts one edit from the change history against freshly synced state, then uploads the reversal. */
    suspend fun undoChange(id: String): UndoResult =
        locked {
            writeLock.requireWritable()
            synchronize()
            val history = ActualChangeHistory(writer)
            val set =
                history.recent(UNDO_SEARCH_LIMIT).firstOrNull { it.id == id }
                    ?: throw ActualEditException("This change is too old to undo", "change_not_found")
            history.undo(set).also { synchronize() }
        }

    /** Applies a budget edit against freshly synced state, then uploads it, as the gateway's maintenance routes did. */
    suspend fun <T> edit(
        today: String,
        block: (ActualBudgetEdits) -> T,
    ): T =
        locked {
            writeLock.requireWritable()
            synchronize()
            runSchedules(today)
            val result = writer.atOneMoment { block(ActualBudgetEdits(writer, { today }, release = { server.knownRelease })) }
            runSchedulesLocally(today)
            syncWhenPossible()
            result
        }

    /**
     * Syncs, carrying on with the device's copy when Actual can't be reached. An edit already saved stays in the local
     * log and goes up with the next sync, so it still counts as made and isn't repeated by a retry.
     */
    private suspend fun syncWhenPossible() {
        try {
            synchronize()
        } catch (error: kotlin.coroutines.cancellation.CancellationException) {
            throw error
        } catch (_: Exception) {
        }
    }

    suspend fun submit(
        operationId: String,
        transactionId: String,
        action: String,
        patch: JsonObject,
        baseSnapshot: JsonObject?,
        group: String? = null,
    ) = locked {
        writeLock.requireWritable()
        operations.submit(operationId, transactionId, action, patch, baseSnapshot, group)
    }

    internal suspend fun outcome(operationId: String) = locked { operations.find(operationId) }

    /**
     * Applies a transaction assigned to this budget's direct outbox. The caller must establish ownership of the
     * outbox before switching from the gateway.
     */
    internal suspend fun submit(operation: OutboxOperationEntity): OperationOutcome {
        if (operation.budgetId != groupId || operation.recordType != "transaction") {
            throw BudgetSyncProtocolException("The operation does not belong to this direct transaction outbox")
        }
        val action =
            when (operation.action) {
                "CREATE" -> "create"
                "UPDATE" -> "update"
                "DELETE" -> "delete"
                else -> throw BudgetSyncProtocolException("This action is unavailable in the direct transaction outbox")
            }
        return submit(
            operation.operationId,
            operation.recordId,
            action,
            BudgetSyncJson.parseJsonObject(operation.patchJson),
            operation.baseSnapshotJson?.let(BudgetSyncJson::parseJsonObject),
            bulkGroupOf(operation.idempotencyKey),
        )
    }

    /** A consistent copy of the budget's database, taken under the sync lock so no edit or sync is half written. */
    suspend fun snapshot(
        files: ActualBudgetFiles,
        budgetId: String,
    ): ByteArray = locked { files.snapshot(budgetId) { path -> files.exportPlain(budgetId, db, path) } }

    suspend fun close() = locked { db.close() }

    internal fun closeNow() = db.close()

    companion object {
        private const val UNDO_SEARCH_LIMIT = 200
        private const val UNREADABLE_TRANSACTION = "unreadable_transaction"

        /**
         * [install] opens a new local database from the downloaded SQLite bytes. Keep it separate from any existing
         * budget until the initial sync succeeds. Persist [groupId] with the installed database for [reopen].
         */
        suspend fun download(
            server: ActualServerClient,
            fileId: String,
            now: () -> Long,
            newId: () -> String,
            expectedGroupId: String?,
            unlock: suspend (ActualKeyInfo) -> ActualBudgetKey,
            installSealed: ((ByteArray, ActualBudgetKey, ActualKeyInfo) -> ActualDatabase)? = null,
            install: (ByteArray) -> ActualDatabase,
        ): ActualDirectBudget {
            val info = server.fileInfo(fileId)
            val groupId = checkedGroupId(info.groupId, expectedGroupId)
            val keyInfo = info.encryptMeta?.let { server.keyInfo(fileId) }
            val key = keyInfo?.let { unlock(it) }
            val archive = server.download(fileId).let { bytes -> if (key != null) key.decrypt(bytes, info.encryptMeta) else bytes }
            val data = ZipArchive.read(archive)["db.sqlite"] ?: throw ActualServerException("invalid-budget-archive")
            val db = if (key != null && installSealed != null) installSealed(data, key, keyInfo) else install(data)
            if (keyInfo != null) saveKeyInfo(db, keyInfo)
            return open(db, server, fileId, groupId, now, newId, downloaded = true, key)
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
        ): ActualDirectBudget =
            try {
                ActualDirectBudget(db, server, fileId, groupId, now, newId, downloaded, key)
            } catch (error: Throwable) {
                runCatching { db.close() }
                throw error
            }
    }

    /**
     * Background sync can open a second copy of this budget, so copies share one lock and reload the saved clock. A
     * block already holding the lock runs straight away, so an edit can sync without letting go of the budget.
     */
    private suspend fun <T> locked(block: suspend () -> T): T {
        if (currentCoroutineContext()[ProcessLockHeld] != null) return block()
        return withContext(Dispatchers.IO) {
            processLock.withLock {
                withContext(ProcessLockHeld()) {
                    store.reload(clock)
                    block()
                }
            }
        }
    }
}

private val processLock = Mutex()

internal class DirectProjection(
    val snapshot: RemoteBudgetSnapshot,
    val state: String,
)

private class ProcessLockHeld : AbstractCoroutineContextElement(ProcessLockHeld) {
    companion object Key : CoroutineContext.Key<ProcessLockHeld>
}

private const val QUERY_CHUNK = 500

/** A bank download's apply failure other than cancellation, returned so the sync can go on to the next account. */
private fun bankApplyFailure(apply: () -> Unit): Exception? =
    try {
        apply()
        null
    } catch (error: UnsupportedRuleException) {
        error
    } catch (error: Exception) {
        if (error is CancellationException) throw error
        error
    }

private fun checkedGroupId(
    groupId: String?,
    expectedGroupId: String?,
): String {
    if (groupId == null) throw ActualServerException("missing-group-id")
    if (expectedGroupId != null && groupId != expectedGroupId) throw ActualServerException("file-has-reset")
    return groupId
}
