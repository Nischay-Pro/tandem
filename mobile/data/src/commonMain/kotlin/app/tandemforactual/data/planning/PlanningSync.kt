package app.tandemforactual.data.planning

import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.isLocked
import app.tandemforactual.data.store.requireWritable
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** A sealed record as extension sync stores it. */
data class RemotePlanningRecord(
    val recordId: String,
    val recordType: String,
    val schemaVersion: Int,
    val revision: Long,
    val deleted: Boolean,
    val iv: ByteArray,
    val ciphertext: ByteArray,
    val seq: Long,
)

sealed interface RemoteWrite {
    data class Stored(
        val seq: Long,
    ) : RemoteWrite

    data class Conflict(
        val current: RemotePlanningRecord?,
    ) : RemoteWrite
}

data class RemotePlanningPage(
    val records: List<RemotePlanningRecord>,
    val cursor: Long,
    val hasMore: Boolean,
    val restored: Boolean = false,
    val pruned: Boolean = false,
)

/** The extension sync service for one budget. */
interface PlanningTransport {
    suspend fun key(): WrappedPlanningKey?

    suspend fun putKey(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ): Boolean

    suspend fun changes(
        after: Long,
        anchor: String? = null,
    ): RemotePlanningPage

    suspend fun put(
        recordId: String,
        recordType: String,
        schemaVersion: Int,
        revision: Long,
        baseRevision: Long?,
        deleted: Boolean,
        iv: ByteArray,
        ciphertext: ByteArray,
    ): RemoteWrite
}

data class PlanningSyncResult(
    val uploaded: Int,
    val downloaded: Int,
    val cursor: Long,
    val anchor: String? = null,
)

/**
 * Exchanges one budget's sealed planning records with extension sync. Local edits go up as the next server revision; if
 * another device got there first, the edit is re-based on the newest revision so the latest writer wins, except that an
 * edit never brings back a record another device deleted. A record marked
 * private stays on this device; one that was shared before goes up as a deletion so other devices drop it. The cursor only
 * advances after received records are stored, and a failure leaves local edits pending for the next attempt. While
 * [writeLock] is locked it only downloads: local edits and this device's key wait until it's unlocked.
 */
class PlanningSync(
    private val dao: PlanningRecordDao,
    private val budgetId: String,
    private val transport: PlanningTransport,
    private val writeLock: WriteLock = UnlockedWriteLock,
) {
    /** Agrees on one planning key: shares this device's key if none exists yet, else adopts the shared one. */
    suspend fun agreeOnKey(
        localKey: ByteArray,
        secret: ByteArray,
    ): ByteArray {
        val shared = transport.key()
        if (shared == null) {
            if (writeLock.isLocked()) return localKey
            if (transport.putKey(PlanningKeys.wrap(localKey, secret, budgetId), null)) return localKey
            return PlanningKeys.unwrap(checkNotNull(transport.key()), secret, budgetId)
        }
        return PlanningKeys.unwrap(shared, secret, budgetId)
    }

    /**
     * Replaces the shared planning key, as after losing a device: takes in other devices' edits, queues every record to
     * upload again, swaps the wrapped key only if it is still [from], then moves local records and [keep] over to [to].
     * Devices that don't know [newSecret] can no longer unwrap the key. Returns false when another device's key change won.
     */
    suspend fun rotate(
        from: ByteArray,
        to: ByteArray,
        newSecret: ByteArray,
        keep: (ByteArray) -> Unit,
    ): Boolean {
        writeLock.requireWritable(budgetId)
        downloadChanges(transport.changes(0), 0, null)
        dao.requeueAll(budgetId)
        if (!transport.putKey(PlanningKeys.wrap(to, newSecret, budgetId), PlanningKeys.keyId(from))) return false
        switchKey(from, to, keep)
        return true
    }

    /**
     * Re-seals local records under [to] before [keep] stores it, so a switch cut short never leaves records under a key
     * this device no longer has; the second pass takes in edits saved under [from] meanwhile.
     */
    suspend fun switchKey(
        from: ByteArray,
        to: ByteArray,
        keep: (ByteArray) -> Unit,
    ) {
        rekey(PlanningCipher(from), PlanningCipher(to))
        keep(to)
        rekey(PlanningCipher(from), PlanningCipher(to))
    }

    /** Re-seals every local record under [to], after another device's key has been adopted. */
    suspend fun rekey(
        from: PlanningCipher,
        to: PlanningCipher,
    ) {
        for (record in dao.all(budgetId)) {
            val identity =
                PlanningCipher.identity(
                    budgetId,
                    record.recordId,
                    record.recordType,
                    record.schemaVersion,
                    record.revision,
                    record.deleted,
                )
            val plaintext = runCatching { from.open(record.iv, record.ciphertext, identity) }.getOrNull() ?: continue
            val (iv, sealed) = to.seal(plaintext, identity)
            dao.replace(record, record.copy(iv = iv, ciphertext = sealed))
        }
    }

    /** [anchor] is the record received at [cursor]; both come from the previous result. */
    suspend fun sync(
        cipher: PlanningCipher,
        cursor: Long,
        anchor: String? = null,
    ): PlanningSyncResult {
        val sending = !writeLock.isLocked()
        var uploaded = if (sending) uploadPending(cipher) else 0
        val first = transport.changes(cursor, anchor)
        if (!first.restored) return downloadChanges(first, cursor, anchor).copy(uploaded = uploaded)
        val result = recoverFromRestore(cipher, first.pruned)
        if (sending) uploaded += uploadPending(cipher)
        return result.copy(uploaded = uploaded)
    }

    /**
     * The service was restored from a backup older than this device's cursor. Downloads everything again, keeps local
     * records newer than the restored copies and queues them, and anything the service lost, to upload again. When
     * deletions this device never saw were [pruned], a synced record the service no longer holds was deleted elsewhere,
     * so it is dropped here too unless it is private.
     */
    private suspend fun recoverFromRestore(
        cipher: PlanningCipher,
        pruned: Boolean,
    ): PlanningSyncResult {
        val seen = mutableSetOf<String>()
        var after = 0L
        var anchor: String? = null
        var downloaded = 0
        var pages = 0
        do {
            val page = transport.changes(after)
            checkProgress(page, after, ++pages)
            for (remote in page.records) {
                seen += remote.recordId
                val local = dao.find(budgetId, remote.recordId)
                when {
                    local?.pendingUpload == true || local?.syncedRevision == remote.revision -> {}

                    local != null && local.syncedRevision > remote.revision -> {
                        dao.requeue(budgetId, remote.recordId)
                    }

                    dao.storeReceived(remote.toEntity()) -> {
                        downloaded++
                    }
                }
            }
            after = page.cursor
            anchor = page.records.lastOrNull()?.recordId ?: anchor
        } while (page.hasMore)
        for (record in dao.all(budgetId).filter { it.recordId !in seen }) {
            when {
                pruned && record.syncedRevision > 0 && !isPrivateCopy(cipher, record) -> dao.forget(budgetId, record.recordId)
                !record.pendingUpload -> dao.requeueAsNew(budgetId, record.recordId)
            }
        }
        return PlanningSyncResult(0, downloaded, after, anchor)
    }

    /**
     * Uploads each pending record on its own, so one the service refuses stays queued for next time instead of stopping
     * the rest, and the download that follows still runs.
     */
    private suspend fun uploadPending(cipher: PlanningCipher): Int {
        var uploaded = 0
        for (record in dao.pending(budgetId)) {
            try {
                if (uploadRecord(cipher, record)) uploaded++
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                continue
            }
        }
        return uploaded
    }

    /** Uploads one pending record, true once the service has stored it. */
    private suspend fun uploadRecord(
        cipher: PlanningCipher,
        record: PlanningRecordEntity,
    ): Boolean {
        val plaintext =
            cipher.open(
                record.iv,
                record.ciphertext,
                PlanningCipher.identity(
                    budgetId,
                    record.recordId,
                    record.recordType,
                    record.schemaVersion,
                    record.revision,
                    record.deleted,
                ),
            )
        var base = record.syncedRevision.takeIf { it > 0 }
        val private =
            !record.deleted &&
                runCatching { isPrivate(Json.parseToJsonElement(plaintext.decodeToString()).jsonObject) }.getOrDefault(false)
        if (private && base == null) {
            dao.replace(record, record.copy(pendingUpload = false))
            return false
        }
        var attempts = 0
        while (attempts++ < 2) {
            val revision = (base ?: 0) + 1
            val identity =
                PlanningCipher.identity(budgetId, record.recordId, record.recordType, record.schemaVersion, revision, record.deleted)
            val (iv, sealed) = cipher.seal(plaintext, identity)
            val (sentIv, sent) =
                if (private) {
                    cipher.seal(
                        ByteArray(0),
                        PlanningCipher.identity(budgetId, record.recordId, record.recordType, record.schemaVersion, revision, true),
                    )
                } else {
                    iv to sealed
                }
            val result =
                transport.put(
                    record.recordId,
                    record.recordType,
                    record.schemaVersion,
                    revision,
                    base,
                    record.deleted || private,
                    sentIv,
                    sent,
                )
            if (result is RemoteWrite.Stored) {
                val stored =
                    record.copy(revision = revision, syncedRevision = revision, iv = iv, ciphertext = sealed, pendingUpload = false)
                if (!dao.replace(record, stored)) dao.setSyncedRevision(budgetId, record.recordId, revision)
                return true
            }
            val current = (result as RemoteWrite.Conflict).current
            if (current?.deleted == true && !record.deleted && record.syncedRevision > 0) {
                adoptDeletion(record, current)
                return false
            }
            base = current?.revision
        }
        return false
    }

    /**
     * Another device deleted the record while this one edited a copy it had synced; the deletion stands so the record
     * doesn't come back. A record created here without a synced copy is new, so it still goes up.
     */
    private suspend fun adoptDeletion(
        record: PlanningRecordEntity,
        deletion: RemotePlanningRecord,
    ) {
        dao.replace(record, deletion.toEntity())
    }

    private suspend fun downloadChanges(
        first: RemotePlanningPage,
        from: Long,
        anchor: String?,
    ): PlanningSyncResult {
        var page = first
        var after = from
        var last = anchor
        var downloaded = 0
        var pages = 1
        while (true) {
            checkProgress(page, after, pages)
            last = page.records.lastOrNull()?.recordId ?: last
            for (remote in page.records) {
                if (dao.storeReceived(remote.toEntity())) downloaded++
            }
            if (!page.hasMore) return PlanningSyncResult(0, downloaded, page.cursor, last)
            after = page.cursor
            page = transport.changes(after, last)
            pages++
        }
    }

    /** Stops a feed that keeps saying there is more without moving its cursor forward, or that never ends. */
    private fun checkProgress(
        page: RemotePlanningPage,
        after: Long,
        pages: Int,
    ) {
        check(!page.hasMore || page.cursor > after) { "Planning change page made no cursor progress" }
        check(pages <= MAX_CHANGE_PAGES) { "Planning change feed has too many pages" }
    }

    /** Whether a local record is private; one that can't be opened counts as private so it is never dropped. */
    private fun isPrivateCopy(
        cipher: PlanningCipher,
        record: PlanningRecordEntity,
    ): Boolean {
        if (record.deleted) return false
        val identity =
            PlanningCipher.identity(
                budgetId,
                record.recordId,
                record.recordType,
                record.schemaVersion,
                record.revision,
                record.deleted,
            )
        return runCatching {
            isPrivate(Json.parseToJsonElement(cipher.open(record.iv, record.ciphertext, identity).decodeToString()).jsonObject)
        }.getOrDefault(true)
    }

    private fun RemotePlanningRecord.toEntity() =
        PlanningRecordEntity(
            budgetId,
            recordId,
            recordType,
            schemaVersion,
            revision,
            seq,
            deleted,
            iv,
            ciphertext,
            pendingUpload = false,
            syncedRevision = revision,
        )
}

private const val MAX_CHANGE_PAGES = 10_000
