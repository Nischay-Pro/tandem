package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.inOneWrite
import app.tandemforactual.data.store.requireWritable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private val UNLISTED_TYPES = setOf(YearReviewSetting.TYPE, HiddenPurchase.TYPE, UndoneChange.TYPE)

/**
 * Reads and writes one budget's planning records. Writes become per-field messages sealed with the budget's planning
 * key, which [PlanningSync] exchanges with other devices; [writeLock] guards writes.
 */
class PlanningStore(
    internal val dao: PlanningRecordDao,
    internal val budgetId: String,
    private val currentCipher: () -> PlanningCipher,
    internal val writeLock: WriteLock,
    private val now: () -> Long,
) {
    constructor(
        dao: PlanningRecordDao,
        budgetId: String,
        cipher: PlanningCipher,
        writeLock: WriteLock = UnlockedWriteLock,
        now: () -> Long,
    ) : this(dao, budgetId, { cipher }, writeLock, now)

    /** Read on every use, so records stay readable after this device adopts a key shared by another device. */
    internal val cipher: PlanningCipher get() = currentCipher()

    internal val log = PlanningLog(dao, budgetId, now = now)
    private val undoLog = PlanningUndo(dao, budgetId, log)

    private fun open(record: PlanningRecordEntity): JsonObject =
        Json
            .parseToJsonElement(
                cipher
                    .open(record.iv, record.ciphertext, PlanningCipher.recordIdentity(record.budgetId, record.recordId, record.recordType))
                    .decodeToString(),
            ).jsonObject

    /** Records of one type. A record this key can't open is left out rather than shown wrongly. */
    fun observe(recordType: String): Flow<List<Pair<String, JsonObject>>> =
        dao.observe(budgetId, recordType).map { records ->
            records.mapNotNull { record -> runCatching { record.recordId to open(record) }.getOrNull() }
        }

    /** One live record's body, or null when it is missing, deleted or sealed with a key this device doesn't hold. */
    suspend fun find(recordId: String): JsonObject? =
        dao.find(budgetId, recordId)?.takeIf { !it.deleted }?.let { record -> runCatching { open(record) }.getOrNull() }

    /**
     * Every live planning record as id, type and body, for a backup; records this key can't open are left out, and so
     * are receipt photos when the budget leaves them out of backups. The photos' parts aren't here: [backupPhotos]
     * reads each photo when its turn comes.
     */
    suspend fun backupRecords(): List<Triple<String, String, JsonObject>> =
        dao
            .liveBut(budgetId, ReceiptPhotos.PART_TYPE)
            .filter { isBackedUp(it.recordType) }
            .mapNotNull { record -> runCatching { Triple(record.recordId, record.recordType, open(record)) }.getOrNull() }
            .let(ReceiptPhotos::forBackup)
            .sortedWith(compareBy({ it.second }, { it.first }))

    /** Records the fields that changed as messages stamped with this budget's clock, then rebuilds the record from them. */
    suspend fun put(
        recordId: String,
        recordType: String,
        body: JsonObject,
    ) {
        writeLock.requireWritable(budgetId)
        log.write(cipher, recordType, recordId, body, deleted = false)
    }

    suspend fun delete(
        recordId: String,
        recordType: String,
    ) {
        writeLock.requireWritable(budgetId)
        log.write(cipher, recordType, recordId, JsonObject(emptyMap()), deleted = true)
    }

    /** Where this device's planning changes stand now; [undoSince] takes back everything saved after it. */
    suspend fun changeMark(): String = log.mark().toString()

    /** Undoes this device's changes after [mark] by writing the earlier values as new, synced changes. */
    suspend fun undoSince(mark: String): UndoResult {
        writeLock.requireWritable(budgetId)
        return undoLog.undoSince(cipher, mark)
    }

    /** The newest planning changes from every device, as Change history shows them. */
    suspend fun history(limit: Int): PlanningHistory = PlanningHistory(log.mark().node, undoLog.history(cipher, limit))

    /** Undoes one change set from [history], the way undoing a budget change does. */
    suspend fun undo(changeId: String): UndoResult {
        writeLock.requireWritable(budgetId)
        val before = changeMark()
        return undoLog.undo(cipher, changeId).also { it.wrote = before to changeMark() }
    }

    /** Records with changes extension sync hasn't stored yet; a receipt photo counts while any of its parts waits. */
    fun pendingChanges(): Flow<List<PendingPlanningChange>> =
        combine(
            dao.observePendingBut(budgetId, ReceiptPhotos.PART_TYPE),
            dao.observePendingIds(budgetId, ReceiptPhotos.PART_TYPE),
            dao.observeRecordIds(budgetId),
        ) { rows, partIds, _ ->
            // Year in review choices show there, and marks of what was undone follow from another change.
            val listed =
                rows.filter { it.recordType !in UNLISTED_TYPES }.groupBy { it.recordId }.map { (recordId, cells) ->
                    val fields = cells.map { it.field }.filter { it != TOMBSTONE }
                    PendingPlanningChange(cells.first().recordType, recordId, fields, find(recordId))
                }
            // The small photo record can be stored while its parts are refused, as when storage is full.
            val photos = partIds.map(ReceiptPhotos::keyOfPart).toSet() - listed.map { it.recordId }.toSet()
            listed +
                photos.map { key ->
                    val record = find(key)
                    PendingPlanningChange(ReceiptPhotos.TYPE, key, record?.keys?.toList().orEmpty(), record)
                }
        }

    companion object {
        /** Planning and profile records are what a planning backup holds; anything else on the device stays out. */
        fun isBackedUp(recordType: String): Boolean = recordType.startsWith("planning.") || recordType.startsWith("profile.")
    }
}

/**
 * Saves [records] in one write to [database], which holds this store, so an interruption leaves none of them. A receipt
 * photo among them is read from its file in [photoFiles]. [saved] hears how many are written so far.
 */
suspend fun PlanningStore.putAll(
    database: TandemDatabase,
    records: List<Triple<String, String, JsonObject>>,
    photoFiles: Map<String, String> = emptyMap(),
    saved: (Int) -> Unit,
) {
    writeLock.requireWritable(budgetId)
    withPlanningLock {
        // A replaced copy would pass the writes on to another database, from inside this one's write.
        dao.requireNotReplaced()
        database.inOneWrite {
            val moment = log.momentFor(records.map { it.first })
            records.forEachIndexed { index, (recordId, recordType, body) ->
                val photo = photoFiles[recordId].takeIf { recordType == ReceiptPhotos.TYPE }
                if (photo != null) {
                    writePhoto(recordId, body, photo, moment)
                } else {
                    log.writeLocked(cipher, recordType, recordId, body, deleted = false, moment)
                }
                saved(index + 1)
            }
        }
    }
}

/** Saves a restored photo's parts and then its record, reading the photo only now. */
private suspend fun PlanningStore.writePhoto(
    recordId: String,
    body: JsonObject,
    path: String,
    moment: Long,
) {
    val jpeg = restoredPhoto(path) ?: return
    ReceiptPhotos.partsOf(recordId, body, jpeg).forEach { (id, part) ->
        log.writeLocked(cipher, ReceiptPhotos.PART_TYPE, id, part, deleted = false, moment)
    }
    log.writeLocked(cipher, ReceiptPhotos.TYPE, recordId, body, deleted = false, moment)
}
