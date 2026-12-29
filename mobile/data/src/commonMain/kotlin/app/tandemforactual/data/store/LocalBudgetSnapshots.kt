package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.BudgetSnapshotProgressEntity
import app.tandemforactual.data.database.BudgetSnapshotRecordEntity
import app.tandemforactual.data.database.BudgetSyncStateEntity
import app.tandemforactual.data.database.RemoteBudgetRecordKey
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val TOMBSTONE_ID_CHUNK = 500

suspend fun LocalBudgetRepository.markSyncStarted(budgetId: String) {
    requireIdentifier(budgetId, "budgetId")
    database.withWriteTransaction {
        val old = database.budgetSyncStateDao().find(budgetId)
        database.budgetSyncStateDao().put(
            BudgetSyncStateEntity(
                budgetId = budgetId,
                generation = old?.generation ?: "",
                cursor = old?.cursor,
                status = BudgetSyncStatus.SYNCING.name,
                lastAttemptAtEpochMs = now(),
                lastSyncedAtEpochMs = old?.lastSyncedAtEpochMs,
                lastErrorCode = old?.lastErrorCode,
            ),
        )
    }
}

/**
 * Fails instead when every budget was erased since [budgetErasures] was [began]. A sync that was only stopped isn't a
 * failure: it leaves the state from before it started.
 */
suspend fun LocalBudgetRepository.markSyncFailed(
    budgetId: String,
    errorCode: String,
    began: Int = budgetErasures.value,
) {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(errorCode, "errorCode")
    database.withWriteTransaction {
        stopIfErasedSince(began)
        val old = database.budgetSyncStateDao().find(budgetId)
        if (errorCode == CANCELLED_SYNC) {
            if (old?.status == BudgetSyncStatus.SYNCING.name) restoreStateBeforeSync(old)
            return@withWriteTransaction
        }
        database.budgetSyncStateDao().put(
            BudgetSyncStateEntity(
                budgetId = budgetId,
                generation = old?.generation ?: "",
                cursor = old?.cursor,
                status = BudgetSyncStatus.FAILED.name,
                lastAttemptAtEpochMs = now(),
                lastSyncedAtEpochMs = old?.lastSyncedAtEpochMs,
                lastErrorCode = errorCode,
            ),
        )
    }
}

/** [markSyncStarted] keeps the error code and the last success, which tell what the status was before it. */
private suspend fun LocalBudgetRepository.restoreStateBeforeSync(started: BudgetSyncStateEntity) {
    val status =
        when (started.lastErrorCode) {
            GENERATION_CHANGED, CURSOR_MISMATCH -> BudgetSyncStatus.NEEDS_FULL_SYNC
            null -> BudgetSyncStatus.READY.takeIf { started.lastSyncedAtEpochMs != null }
            else -> BudgetSyncStatus.FAILED
        }
    if (status == null) {
        database.budgetSyncStateDao().deleteBudget(started.budgetId)
    } else {
        database.budgetSyncStateDao().put(started.copy(status = status.name))
    }
}

/**
 * Applies a full snapshot only if the stored checkpoint still matches the value captured before the request.
 * This prevents a delayed snapshot from replacing changes already applied from a newer change page.
 */
suspend fun LocalBudgetRepository.applyFullSnapshot(
    budgetId: String,
    generation: String,
    cursor: String,
    expectedCheckpoint: BudgetSyncCheckpoint?,
    records: List<RemoteBudgetRecord>,
    displaySettings: BudgetDisplaySettings? = null,
): FullSnapshotResult {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(generation, "generation")
    requireIdentifier(cursor, "cursor")
    val recordKeys = mutableSetOf<Pair<String, String>>()
    var generationMismatch = false
    var duplicateRecords = false
    records.forEach { record ->
        validateRemoteRecord(record, budgetId)
        if (record.generation != generation) generationMismatch = true
        if (!recordKeys.add(record.recordType to record.recordId)) duplicateRecords = true
    }
    if (generationMismatch) {
        throw InvalidLocalWriteException("A record generation must match its full snapshot")
    }
    if (duplicateRecords) {
        throw InvalidLocalWriteException("A full snapshot cannot contain duplicate records")
    }
    return database.withWriteTransaction {
        val syncStateDao = database.budgetSyncStateDao()
        val currentState = syncStateDao.find(budgetId)
        val currentCheckpoint = currentState?.let { BudgetSyncCheckpoint(it.generation, it.cursor) }
        if (currentCheckpoint != expectedCheckpoint) {
            return@withWriteTransaction FullSnapshotResult.STALE_CHECKPOINT
        }
        val recordDao = database.budgetRecordDao()
        val localOverlays = recordDao.findLocalOverlays(budgetId).associateBy { it.recordType to it.recordId }
        if (records.isNotEmpty()) {
            recordDao.putAll(
                records.map { record ->
                    record.toEntity(localOverlays[record.recordType to record.recordId])
                },
            )
        }
        recordDao
            .findRemoteRecordKeys(budgetId)
            .filterNot { it.recordType == "budget-settings" || (it.recordType to it.recordId) in recordKeys }
            .groupBy(RemoteBudgetRecordKey::recordType)
            .forEach { (recordType, staleKeys) ->
                staleKeys.map(RemoteBudgetRecordKey::recordId).chunked(TOMBSTONE_ID_CHUNK).forEach { recordIds ->
                    recordDao.tombstoneRemoteRecords(budgetId, recordType, recordIds)
                }
            }
        finishSnapshot(budgetId, generation, cursor, displaySettings)
        FullSnapshotResult.APPLIED
    }
}

suspend fun LocalBudgetRepository.beginPagedSnapshot(
    budgetId: String,
    generation: String,
    cursor: String,
    expectedCheckpoint: BudgetSyncCheckpoint?,
) {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(generation, "generation")
    requireIdentifier(cursor, "cursor")
    val snapshotKey = snapshotKey(generation, cursor)
    database.withWriteTransaction {
        val snapshotDao = database.budgetSnapshotDao()
        snapshotDao.deleteRecords(budgetId)
        snapshotDao.putProgress(
            BudgetSnapshotProgressEntity(
                budgetId = budgetId,
                snapshotKey = snapshotKey,
                generation = generation,
                cursor = cursor,
                expectedGeneration = expectedCheckpoint?.generation,
                expectedCursor = expectedCheckpoint?.cursor,
            ),
        )
    }
}

suspend fun LocalBudgetRepository.stageSnapshotPage(
    budgetId: String,
    generation: String,
    cursor: String,
    records: List<RemoteBudgetRecord>,
) {
    requireIdentifier(budgetId, "budgetId")
    val snapshotKey = snapshotKey(generation, cursor)
    val staged = stagedPage(budgetId, generation, records).map { it.toSnapshotRecord(snapshotKey) }
    database.withWriteTransaction {
        val progress = database.budgetSnapshotDao().findProgress(budgetId)
        if (progress?.snapshotKey != snapshotKey) {
            throw InvalidLocalWriteException("Snapshot page does not match the active snapshot")
        }
        if (staged.isNotEmpty()) database.budgetSnapshotDao().putAll(staged)
    }
}

suspend fun LocalBudgetRepository.finishPagedSnapshot(
    budgetId: String,
    generation: String,
    cursor: String,
    displaySettings: BudgetDisplaySettings?,
): FullSnapshotResult {
    requireIdentifier(budgetId, "budgetId")
    val snapshotKey = snapshotKey(generation, cursor)
    return database.withWriteTransaction {
        val syncStateDao = database.budgetSyncStateDao()
        val snapshotDao = database.budgetSnapshotDao()
        val progress = snapshotDao.findProgress(budgetId)
        if (progress?.snapshotKey != snapshotKey) {
            throw InvalidLocalWriteException("Snapshot finalization does not match the active snapshot")
        }
        val currentState = syncStateDao.find(budgetId)
        val currentCheckpoint = currentState?.let { BudgetSyncCheckpoint(it.generation, it.cursor) }
        val expectedCheckpoint =
            progress.expectedGeneration?.let {
                BudgetSyncCheckpoint(it, progress.expectedCursor)
            }
        if (currentCheckpoint != expectedCheckpoint) {
            snapshotDao.deleteRecords(budgetId)
            snapshotDao.deleteProgress(budgetId)
            return@withWriteTransaction FullSnapshotResult.STALE_CHECKPOINT
        }
        copyStagedSnapshot(budgetId, snapshotKey)
        database.budgetRecordDao().tombstoneRemoteRecordsMissingFromSnapshot(budgetId, snapshotKey)
        finishSnapshot(budgetId, generation, cursor, displaySettings)
        snapshotDao.deleteRecords(budgetId)
        snapshotDao.deleteProgress(budgetId)
        FullSnapshotResult.APPLIED
    }
}

private suspend fun LocalBudgetRepository.finishSnapshot(
    budgetId: String,
    generation: String,
    cursor: String,
    displaySettings: BudgetDisplaySettings?,
) {
    displaySettings?.let { storeBudgetDisplaySettings(budgetId, generation, it) }
    markEditsForDeletedRecords(budgetId)
    database.budgetRecordDao().repairStrandedPartOverlays(budgetId)
    database.budgetRecordDao().showSettledDeletes(budgetId)
    database.budgetRecordDao().releasePayeeOverlays(budgetId)
    database.budgetRecordDao().deleteSupersededTransferSides(budgetId)
    showWaitingTransferSides(budgetId)
    database.budgetSyncStateDao().put(
        BudgetSyncStateEntity(
            budgetId = budgetId,
            generation = generation,
            cursor = cursor,
            status = BudgetSyncStatus.READY.name,
            lastAttemptAtEpochMs = now(),
            lastSyncedAtEpochMs = now(),
            lastErrorCode = null,
        ),
    )
    reconcilePostedBills(budgetId)
}

private fun LocalBudgetRepository.stagedPage(
    budgetId: String,
    generation: String,
    records: List<RemoteBudgetRecord>,
): List<RemoteBudgetRecord> {
    val identities = mutableSetOf<Pair<String, String>>()
    records.forEach { record ->
        validateRemoteRecord(record, budgetId)
        if (record.generation != generation) {
            throw InvalidLocalWriteException("A record generation must match its snapshot page")
        }
        if (!identities.add(record.recordType to record.recordId)) {
            throw InvalidLocalWriteException("A snapshot page cannot contain duplicate records")
        }
    }
    return records
}

private suspend fun LocalBudgetRepository.copyStagedSnapshot(
    budgetId: String,
    snapshotKey: String,
) {
    val snapshotDao = database.budgetSnapshotDao()
    val recordDao = database.budgetRecordDao()
    val localOverlays = recordDao.findLocalOverlays(budgetId).associateBy { it.recordType to it.recordId }
    var page = snapshotDao.findPage(budgetId, snapshotKey, null, null, SNAPSHOT_LOCAL_BATCH_SIZE)
    while (page.isNotEmpty()) {
        recordDao.putAll(page.map { staged -> staged.toRemoteRecord().toEntity(localOverlays[staged.recordType to staged.recordId]) })
        val last = page.last()
        page = snapshotDao.findPage(budgetId, snapshotKey, last.recordType, last.recordId, SNAPSHOT_LOCAL_BATCH_SIZE)
    }
}

internal suspend fun LocalBudgetRepository.storeBudgetDisplaySettings(
    budgetId: String,
    generation: String,
    settings: BudgetDisplaySettings,
) {
    val body =
        buildJsonObject {
            put("currencyCode", settings.currencyCode)
            put("currencySymbol", settings.currencySymbol)
            put("currencyFractionDigits", settings.currencyFractionDigits)
            put("numberFormat", settings.numberFormat?.let { JsonPrimitive(it) } ?: JsonNull)
            put("hideFraction", settings.hideFraction)
            put("currencySymbolPosition", settings.currencySymbolPosition?.let { JsonPrimitive(it) } ?: JsonNull)
            put("currencySpaceBetweenAmountAndSymbol", settings.currencySpaceBetweenAmountAndSymbol)
            put("budgetType", settings.budgetType)
            put("enabledFlags", JsonArray(settings.enabledFlags.sorted().map(::JsonPrimitive)))
            put("firstDayOfWeekIdx", settings.firstDayOfWeekIdx)
            put(UPCOMING_LENGTH_SETTING, settings.upcomingLength)
        }.toString()
    val record =
        BudgetRecordEntity(
            budgetId = budgetId,
            recordType = "budget-settings",
            recordId = "display",
            remoteJson = body,
            remoteRevision = null,
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = generation,
            recordDate = null,
            accountId = null,
            categoryId = null,
            payeeId = null,
            amountMinor = null,
            budgetMonth = null,
        )
    val dao = database.budgetRecordDao()
    if (dao.find(budgetId, "budget-settings", "display") != record) dao.put(record)
}
