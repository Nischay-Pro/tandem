package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase

enum class LocalWriteAction {
    CREATE,
    UPDATE,
    DELETE,
}

enum class LocalWriteStatus {
    QUEUED,
    SENDING,
    UNCERTAIN,
    CONFLICT,
    COMMITTED,
    REJECTED,
    SUPERSEDED,
    DISCARDED,
}

enum class BudgetSyncStatus {
    IDLE,
    SYNCING,
    READY,
    NEEDS_FULL_SYNC,
    FAILED,
}

data class RemoteBudgetRecord(
    val budgetId: String,
    val recordType: String,
    val recordId: String,
    val revision: String,
    val bodyJson: String,
    val generation: String,
    val recordDate: String? = null,
    val accountId: String? = null,
    val categoryId: String? = null,
    val payeeId: String? = null,
    val amountMinor: Long? = null,
    val budgetMonth: String? = null,
    val displayMetadata: BudgetRecordDisplayMetadata? = null,
)

data class LocalRecordProjection(
    val recordDate: String?,
    val accountId: String?,
    val categoryId: String?,
    val payeeId: String?,
    val amountMinor: Long?,
    val budgetMonth: String?,
)

sealed interface BudgetChange {
    val budgetId: String
    val recordType: String
    val recordId: String

    data class Upsert(
        val record: RemoteBudgetRecord,
    ) : BudgetChange {
        override val budgetId: String get() = record.budgetId
        override val recordType: String get() = record.recordType
        override val recordId: String get() = record.recordId
    }

    data class Delete(
        override val budgetId: String,
        override val recordType: String,
        override val recordId: String,
        val revision: String?,
    ) : BudgetChange
}

data class BudgetChangePage(
    val budgetId: String,
    val generation: String,
    val fromCursor: String?,
    val nextCursor: String,
    val changes: List<BudgetChange>,
    val displaySettings: BudgetDisplaySettings? = null,
)

data class BudgetSyncCheckpoint(
    val generation: String,
    val cursor: String?,
)

enum class FullSnapshotResult {
    APPLIED,
    STALE_CHECKPOINT,
}

data class LocalWriteRequest(
    val operationId: String,
    val idempotencyKey: String,
    val budgetId: String,
    val recordType: String,
    val recordId: String,
    val action: LocalWriteAction,
    val baseRevision: String?,
    val baseSnapshotJson: String?,
    val patchJson: String,
    val optimisticJson: String?,
    val createdAtEpochMs: Long,
    val optimisticProjection: LocalRecordProjection? = null,
    val supersedesConflictOperationId: String? = null,
    /** A rejected new transaction this one replaces; it goes only when this one is stored. */
    val replacesRejectedOperationId: String? = null,
)

data class LocalBudgetMutationOutboxItem(
    val operationId: String,
    val budgetId: String,
    val action: String,
    val recordId: String,
    val patchJson: String,
    val createdAtEpochMs: Long,
)

data class LocalScheduleActionOutboxItem(
    val operationId: String,
    val budgetId: String,
    val scheduleId: String,
    val action: String,
    val payloadJson: String,
    val createdAtEpochMs: Long,
)

data class LocalBudgetMutationQueueSnapshot(
    val items: List<OutboxOperationEntity>,
    val metadataJson: String?,
)

data class EnqueuedLocalWrite(
    val operation: OutboxOperationEntity,
    val replayed: Boolean,
    val replacedUnsent: Boolean,
)

enum class ChangePageResult {
    APPLIED,
    NEEDS_FULL_SYNC,
}

class LocalIdempotencyConflictException :
    IllegalStateException(
        "An idempotency key was reused with a different local write",
    )

open class LocalOperationConflictException :
    IllegalStateException(
        "A write for this record is already in flight or needs resolution",
    )

/** The record is a transaction a bill's post will create, which can only be changed once Actual has it. */
class WaitingPostedBillException : LocalOperationConflictException()

/** The record is the other side of a transfer waiting to sync, changed by changing [ownerId], the transaction in [accountName]. */
class WaitingTransferSideException(
    val ownerId: String,
    val accountName: String?,
) : LocalOperationConflictException()

class InvalidLocalWriteException(
    message: String,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause)

/** [writeLock] guards every write that would reach Actual; pass the main database's lock when [database] is a vault. */
class LocalBudgetRepository(
    internal val database: TandemDatabase,
    internal val writeLock: WriteLock = PreferenceWriteLock(database),
    internal val today: () -> String = ::deviceTodayIsoDate,
    internal val now: () -> Long,
) {
    /** How often the created-id table was read, so a test can tell a batch reads it once and a plain write not at all. */
    internal var createdIdReads = 0

    internal val searchTextFill = SearchTextFill()
}
