package app.tandemforactual.data.planning

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * A Tandem-only planning record, such as a savings goal or a debt's terms. Its contents are sealed with the budget's
 * planning key, so the table holds no readable financial details; only the type and revision stay visible for sync.
 */
@Entity(tableName = "planning_records", primaryKeys = ["budgetId", "recordId"])
data class PlanningRecordEntity(
    val budgetId: String,
    val recordId: String,
    val recordType: String,
    val schemaVersion: Int,
    val revision: Long,
    val updatedAtEpochMs: Long,
    val deleted: Boolean,
    val iv: ByteArray,
    val ciphertext: ByteArray,
    val pendingUpload: Boolean,
    @ColumnInfo(defaultValue = "0") val syncedRevision: Long = 0,
) {
    override fun equals(other: Any?): Boolean =
        other is PlanningRecordEntity &&
            budgetId == other.budgetId &&
            recordId == other.recordId &&
            revision == other.revision &&
            deleted == other.deleted &&
            ciphertext.contentEquals(other.ciphertext)

    override fun hashCode(): Int = (budgetId.hashCode() * 31 + recordId.hashCode()) * 31 + revision.hashCode()
}

@Dao
interface PlanningRecordDao {
    @Query("SELECT * FROM planning_records WHERE budgetId = :budgetId AND recordType = :recordType AND deleted = 0 ORDER BY recordId")
    fun observe(
        budgetId: String,
        recordType: String,
    ): Flow<List<PlanningRecordEntity>>

    @Query("SELECT * FROM planning_records WHERE budgetId = :budgetId AND recordId = :recordId")
    suspend fun find(
        budgetId: String,
        recordId: String,
    ): PlanningRecordEntity?

    @Query("SELECT * FROM planning_records WHERE budgetId = :budgetId AND pendingUpload = 1 ORDER BY updatedAtEpochMs")
    suspend fun pending(budgetId: String): List<PlanningRecordEntity>

    @Query("SELECT * FROM planning_records WHERE budgetId = :budgetId")
    suspend fun all(budgetId: String): List<PlanningRecordEntity>

    @Query("SELECT budgetId, recordType FROM planning_records WHERE deleted = 0 AND pendingUpload = 1")
    suspend fun unsyncedRecords(): List<UnsyncedPlanningRecord>

    @Upsert
    suspend fun upsert(record: PlanningRecordEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(record: PlanningRecordEntity): Long

    @Query(
        "UPDATE planning_records SET recordType = :recordType, schemaVersion = :schemaVersion, revision = :revision, updatedAtEpochMs = :updatedAtEpochMs, deleted = :deleted, iv = :iv, ciphertext = :ciphertext, pendingUpload = 0, syncedRevision = :revision WHERE budgetId = :budgetId AND recordId = :recordId AND pendingUpload = 0 AND syncedRevision < :revision",
    )
    suspend fun updateReceived(
        budgetId: String,
        recordId: String,
        recordType: String,
        schemaVersion: Int,
        revision: Long,
        updatedAtEpochMs: Long,
        deleted: Boolean,
        iv: ByteArray,
        ciphertext: ByteArray,
    ): Int

    @Query(
        "UPDATE planning_records SET recordType = :recordType, schemaVersion = :schemaVersion, revision = :revision, updatedAtEpochMs = :updatedAtEpochMs, deleted = :deleted, iv = :iv, ciphertext = :ciphertext, pendingUpload = :pendingUpload, syncedRevision = :syncedRevision WHERE budgetId = :budgetId AND recordId = :recordId AND ciphertext = :expectedCiphertext",
    )
    suspend fun updateIfUnchanged(
        budgetId: String,
        recordId: String,
        recordType: String,
        schemaVersion: Int,
        revision: Long,
        updatedAtEpochMs: Long,
        deleted: Boolean,
        iv: ByteArray,
        ciphertext: ByteArray,
        pendingUpload: Boolean,
        syncedRevision: Long,
        expectedCiphertext: ByteArray,
    ): Int

    @Query("UPDATE planning_records SET syncedRevision = :syncedRevision WHERE budgetId = :budgetId AND recordId = :recordId")
    suspend fun setSyncedRevision(
        budgetId: String,
        recordId: String,
        syncedRevision: Long,
    )

    @Query("UPDATE planning_records SET pendingUpload = 1 WHERE budgetId = :budgetId AND recordId = :recordId")
    suspend fun requeue(
        budgetId: String,
        recordId: String,
    )

    @Query("UPDATE planning_records SET pendingUpload = 1, syncedRevision = 0 WHERE budgetId = :budgetId AND recordId = :recordId")
    suspend fun requeueAsNew(
        budgetId: String,
        recordId: String,
    )

    @Query("UPDATE planning_records SET pendingUpload = 1 WHERE budgetId = :budgetId")
    suspend fun requeueAll(budgetId: String)

    @Query("DELETE FROM planning_records WHERE budgetId = :budgetId AND recordId = :recordId")
    suspend fun forget(
        budgetId: String,
        recordId: String,
    )

    @Query("DELETE FROM planning_records WHERE budgetId = :budgetId")
    suspend fun deleteBudget(budgetId: String)

    @Query("DELETE FROM planning_records")
    suspend fun deleteAll()
}

/** Stores a copy received from sync unless this device holds an unsent edit or the same or a newer copy. */
suspend fun PlanningRecordDao.storeReceived(record: PlanningRecordEntity): Boolean =
    insertIfAbsent(record) != -1L ||
        updateReceived(
            record.budgetId,
            record.recordId,
            record.recordType,
            record.schemaVersion,
            record.revision,
            record.updatedAtEpochMs,
            record.deleted,
            record.iv,
            record.ciphertext,
        ) > 0

/** Writes [after] in place of [before] only if nothing changed the record since [before] was read. */
suspend fun PlanningRecordDao.replace(
    before: PlanningRecordEntity,
    after: PlanningRecordEntity,
): Boolean =
    updateIfUnchanged(
        after.budgetId,
        after.recordId,
        after.recordType,
        after.schemaVersion,
        after.revision,
        after.updatedAtEpochMs,
        after.deleted,
        after.iv,
        after.ciphertext,
        after.pendingUpload,
        after.syncedRevision,
        before.ciphertext,
    ) > 0

data class UnsyncedPlanningRecord(
    val budgetId: String,
    val recordType: String,
)

/** Live planning records that never reached extension sync, across every budget in this database. */
suspend fun PlanningRecordDao.unsyncedPlanningRecords(): List<UnsyncedPlanningRecord> =
    unsyncedRecords().filter { PlanningStore.isBackedUp(it.recordType) }
