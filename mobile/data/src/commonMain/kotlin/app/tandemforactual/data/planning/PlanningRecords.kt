package app.tandemforactual.data.planning

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * A Tandem-only planning record, such as a savings goal or a debt's terms, as rebuilt from its messages. Its contents
 * are sealed with the budget's planning key, so the table holds no readable financial details.
 */
@Entity(tableName = "planning_records", primaryKeys = ["budgetId", "recordId"])
data class PlanningRecordEntity(
    val budgetId: String,
    val recordId: String,
    val recordType: String,
    val updatedAtEpochMs: Long,
    val deleted: Boolean,
    val iv: ByteArray,
    val ciphertext: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is PlanningRecordEntity &&
            budgetId == other.budgetId &&
            recordId == other.recordId &&
            deleted == other.deleted &&
            ciphertext.contentEquals(other.ciphertext)

    override fun hashCode(): Int = budgetId.hashCode() * 31 + recordId.hashCode()
}

/**
 * The newest change this device holds for one field of a planning record, sealed as it travels. A [shared] message is
 * what extension sync holds for its cell; the other kind keeps a private record's fields on this device only. [pending]
 * marks a shared message the service hasn't stored yet.
 */
@Entity(
    tableName = "planning_messages",
    primaryKeys = ["budgetId", "cell", "shared"],
    indices = [Index("budgetId", "recordId")],
)
data class PlanningMessageEntity(
    val budgetId: String,
    val cell: String,
    val shared: Boolean,
    val timestamp: String,
    val recordType: String,
    val recordId: String,
    val field: String,
    val iv: ByteArray,
    val ciphertext: ByteArray,
    val pending: Boolean,
)

internal fun PlanningMessageEntity.sealed() = SealedPlanningMessage(timestamp, cell, iv, ciphertext)

/** A budget's planning clock and how far this device has read the service's message feed. */
@Entity(tableName = "planning_clocks")
data class PlanningClockEntity(
    @PrimaryKey val budgetId: String,
    val timestamp: String,
    val cursor: Long,
)

interface PlanningRecordRows {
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

    @Query("SELECT * FROM planning_records WHERE budgetId = :budgetId")
    suspend fun all(budgetId: String): List<PlanningRecordEntity>

    @Query("SELECT * FROM planning_records WHERE budgetId = :budgetId ORDER BY recordId LIMIT :limit OFFSET :offset")
    suspend fun recordsPage(
        budgetId: String,
        limit: Int,
        offset: Int,
    ): List<PlanningRecordEntity>

    @Upsert
    suspend fun upsert(record: PlanningRecordEntity)

    @Upsert
    suspend fun upsertAll(records: List<PlanningRecordEntity>)

    @Query("DELETE FROM planning_records WHERE budgetId = :budgetId AND recordId = :recordId")
    suspend fun forgetRecord(
        budgetId: String,
        recordId: String,
    )

    @Query(
        "SELECT r.budgetId AS budgetId, r.recordType AS recordType FROM planning_records r WHERE r.deleted = 0 AND EXISTS " +
            "(SELECT 1 FROM planning_messages m WHERE m.budgetId = r.budgetId AND m.recordId = r.recordId AND (m.shared = 0 OR m.pending = 1))",
    )
    suspend fun deviceOnlyRecords(): List<UnsyncedPlanningRecord>

    /** Emits whenever the budget's records change, so lists built from messages pick up the rebuilt record. */
    @Query("SELECT recordId FROM planning_records WHERE budgetId = :budgetId")
    fun observeRecordIds(budgetId: String): Flow<List<String>>

    @Query("DELETE FROM planning_records WHERE budgetId = :budgetId")
    suspend fun deleteRecords(budgetId: String)

    @Query("DELETE FROM planning_records")
    suspend fun deleteAllRecords()
}

interface PlanningBackupReads {
    /** The live records but those of [recordType], which a backup reads by their own route. */
    @Query("SELECT * FROM planning_records WHERE budgetId = :budgetId AND recordType != :recordType AND deleted = 0")
    suspend fun liveBut(
        budgetId: String,
        recordType: String,
    ): List<PlanningRecordEntity>
}

interface PlanningMessageReads {
    @Query("SELECT * FROM planning_messages WHERE budgetId = :budgetId AND recordId = :recordId ORDER BY timestamp")
    suspend fun messagesFor(
        budgetId: String,
        recordId: String,
    ): List<PlanningMessageEntity>

    @Query("SELECT * FROM planning_messages WHERE budgetId = :budgetId ORDER BY timestamp")
    suspend fun allMessages(budgetId: String): List<PlanningMessageEntity>

    @Query("SELECT 1 FROM planning_messages WHERE budgetId = :budgetId LIMIT 1")
    suspend fun hasMessages(budgetId: String): Boolean

    @Query("SELECT 1 FROM planning_messages WHERE budgetId = :budgetId LIMIT 1")
    fun observeHasMessages(budgetId: String): Flow<Boolean>

    @Query("SELECT * FROM planning_messages WHERE budgetId = :budgetId ORDER BY cell, shared LIMIT :limit OFFSET :offset")
    suspend fun messagesPage(
        budgetId: String,
        limit: Int,
        offset: Int,
    ): List<PlanningMessageEntity>

    @Query("SELECT * FROM planning_messages WHERE budgetId = :budgetId AND cell = :cell AND shared = :shared")
    suspend fun message(
        budgetId: String,
        cell: String,
        shared: Boolean,
    ): PlanningMessageEntity?

    @Query("SELECT timestamp FROM planning_messages WHERE budgetId = :budgetId AND shared = 1")
    suspend fun sharedTimestamps(budgetId: String): List<String>
}

/** The messages waiting for extension sync, read a part at a time as photos make them large together. */
interface PlanningOutboxReads {
    @Query(
        "SELECT cell, LENGTH(ciphertext) + LENGTH(iv) AS size FROM planning_messages " +
            "WHERE budgetId = :budgetId AND shared = 1 AND pending = 1 ORDER BY timestamp",
    )
    suspend fun pendingSizes(budgetId: String): List<PendingMessageSize>

    @Query(
        "SELECT * FROM planning_messages WHERE budgetId = :budgetId AND cell IN (:cells) AND shared = 1 AND pending = 1 ORDER BY timestamp",
    )
    suspend fun pendingIn(
        budgetId: String,
        cells: List<String>,
    ): List<PlanningMessageEntity>

    @Query("SELECT 1 FROM planning_messages WHERE budgetId = :budgetId AND shared = 1 AND pending = 1 LIMIT 1")
    suspend fun hasPending(budgetId: String): Boolean

    /** The waiting messages but those of [recordType], whose bytes are too many to hold for a list. */
    @Query(
        "SELECT * FROM planning_messages WHERE budgetId = :budgetId AND shared = 1 AND pending = 1 AND recordType != :recordType " +
            "ORDER BY timestamp",
    )
    fun observePendingBut(
        budgetId: String,
        recordType: String,
    ): Flow<List<PlanningMessageEntity>>

    /** The records of [recordType] with messages waiting, without their contents. */
    @Query(
        "SELECT DISTINCT recordId FROM planning_messages WHERE budgetId = :budgetId AND shared = 1 AND pending = 1 " +
            "AND recordType = :recordType",
    )
    fun observePendingIds(
        budgetId: String,
        recordType: String,
    ): Flow<List<String>>
}

data class PendingMessageSize(
    val cell: String,
    val size: Int,
)

interface PlanningMessageWrites {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessage(message: PlanningMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessages(messages: List<PlanningMessageEntity>)

    @Query(
        "UPDATE planning_messages SET timestamp = :timestamp, recordType = :recordType, recordId = :recordId, field = :field, iv = :iv, " +
            "ciphertext = :ciphertext, pending = :pending WHERE budgetId = :budgetId AND cell = :cell AND shared = :shared AND timestamp < :timestamp",
    )
    suspend fun replaceOlderMessage(
        budgetId: String,
        cell: String,
        shared: Boolean,
        timestamp: String,
        recordType: String,
        recordId: String,
        field: String,
        iv: ByteArray,
        ciphertext: ByteArray,
        pending: Boolean,
    ): Int

    @Query("UPDATE planning_messages SET pending = 0 WHERE budgetId = :budgetId AND cell = :cell AND shared = 1 AND timestamp = :timestamp")
    suspend fun markSent(
        budgetId: String,
        cell: String,
        timestamp: String,
    )

    @Query("UPDATE planning_messages SET pending = 1 WHERE budgetId = :budgetId AND shared = 1")
    suspend fun requeueMessages(budgetId: String)

    @Query("DELETE FROM planning_messages WHERE budgetId = :budgetId AND cell = :cell AND shared = :shared")
    suspend fun forgetMessage(
        budgetId: String,
        cell: String,
        shared: Boolean,
    )

    @Query("DELETE FROM planning_messages WHERE budgetId = :budgetId AND recordId = :recordId AND shared = 0")
    suspend fun forgetLocalMessages(
        budgetId: String,
        recordId: String,
    )

    @Query("DELETE FROM planning_messages WHERE budgetId = :budgetId")
    suspend fun deleteMessages(budgetId: String)

    @Query("DELETE FROM planning_messages")
    suspend fun deleteAllMessages()
}

interface PlanningHistoryRows {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: PlanningHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryPage(entries: List<PlanningHistoryEntity>)

    @Query("SELECT * FROM planning_history WHERE budgetId = :budgetId ORDER BY timestamp DESC LIMIT :limit")
    suspend fun recentHistory(
        budgetId: String,
        limit: Int,
    ): List<PlanningHistoryEntity>

    @Query("SELECT * FROM planning_history WHERE budgetId = :budgetId AND timestamp > :after AND timestamp < :before ORDER BY timestamp")
    suspend fun historyBetween(
        budgetId: String,
        after: String,
        before: String,
    ): List<PlanningHistoryEntity>

    @Query("SELECT * FROM planning_history WHERE budgetId = :budgetId AND timestamp > :after ORDER BY timestamp")
    suspend fun historyAfter(
        budgetId: String,
        after: String,
    ): List<PlanningHistoryEntity>

    @Query("SELECT * FROM planning_history WHERE budgetId = :budgetId")
    suspend fun allHistory(budgetId: String): List<PlanningHistoryEntity>

    @Query("SELECT * FROM planning_history WHERE budgetId = :budgetId ORDER BY rowid LIMIT :limit OFFSET :offset")
    suspend fun historyPage(
        budgetId: String,
        limit: Int,
        offset: Int,
    ): List<PlanningHistoryEntity>

    @Query(
        "DELETE FROM planning_history WHERE budgetId = :budgetId AND timestamp <= " +
            "(SELECT timestamp FROM planning_history WHERE budgetId = :budgetId ORDER BY timestamp DESC LIMIT 1 OFFSET :keep)",
    )
    suspend fun trimHistory(
        budgetId: String,
        keep: Int,
    )

    @Query("DELETE FROM planning_history WHERE budgetId = :budgetId")
    suspend fun deleteHistory(budgetId: String)

    @Query("DELETE FROM planning_history")
    suspend fun deleteAllHistory()
}

interface PlanningClockRows {
    @Query("SELECT * FROM planning_clocks WHERE budgetId = :budgetId")
    suspend fun clock(budgetId: String): PlanningClockEntity?

    @Upsert
    suspend fun saveClock(clock: PlanningClockEntity)

    @Query("DELETE FROM planning_clocks WHERE budgetId = :budgetId")
    suspend fun deleteClock(budgetId: String)

    @Query("DELETE FROM planning_clocks")
    suspend fun deleteAllClocks()
}

@Dao
interface PlanningRecordDao :
    PlanningRecordRows,
    PlanningBackupReads,
    PlanningMessageReads,
    PlanningOutboxReads,
    PlanningMessageWrites,
    PlanningHistoryRows,
    PlanningClockRows

/** Keeps [message] unless this device already holds the same or a newer one for its cell; true when it was stored. */
suspend fun PlanningRecordDao.storeIfNewer(message: PlanningMessageEntity): Boolean =
    insertMessage(message) != -1L ||
        replaceOlderMessage(
            message.budgetId,
            message.cell,
            message.shared,
            message.timestamp,
            message.recordType,
            message.recordId,
            message.field,
            message.iv,
            message.ciphertext,
            message.pending,
        ) > 0

/** Forgets one budget's planning records, messages, clock and history. */
suspend fun PlanningRecordDao.deleteBudget(budgetId: String): Unit = withPlanningLock { deleteBudgetHoldingLock(budgetId) }

/** [deleteBudget] for a caller that already holds [withPlanningLock], which is taken before any transaction, never inside one. */
internal suspend fun PlanningRecordDao.deleteBudgetHoldingLock(budgetId: String) {
    deleteRecords(budgetId)
    deleteMessages(budgetId)
    deleteClock(budgetId)
    deleteHistory(budgetId)
}

/** Forgets every budget's planning data in this database. */
suspend fun PlanningRecordDao.deleteAll() {
    deleteAllRecords()
    deleteAllMessages()
    deleteAllClocks()
    deleteAllHistory()
}

data class UnsyncedPlanningRecord(
    val budgetId: String,
    val recordType: String,
)

/**
 * Live planning records found nowhere else, across every budget in this database: ones kept private, and ones with edits
 * that haven't reached extension sync. Leaves out what the person never entered as such.
 */
suspend fun PlanningRecordDao.deviceOnlyPlanningRecords(): List<UnsyncedPlanningRecord> =
    deviceOnlyRecords().filter { PlanningStore.isBackedUp(it.recordType) && it.recordType !in BOOKKEEPING_TYPES }

private val BOOKKEEPING_TYPES =
    setOf(ReceiptPhotos.PART_TYPE, RecentCurrencies.TYPE, YearReviewSetting.TYPE, HiddenPurchase.TYPE, UndoneChange.TYPE)
