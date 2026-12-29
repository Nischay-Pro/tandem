package app.tandemforactual.data.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "budget_records",
    primaryKeys = ["budgetId", "recordType", "recordId"],
    indices = [
        Index(
            value = ["budgetId", "recordType", "accountId", "recordDate", "sortOrder", "recordId"],
            orders = [Index.Order.ASC, Index.Order.ASC, Index.Order.ASC, Index.Order.DESC, Index.Order.DESC, Index.Order.ASC],
        ),
        Index(value = ["budgetId", "recordType", "categoryId", "recordDate"]),
        Index(value = ["budgetId", "recordType", "parentId"]),
        Index(value = ["budgetId", "recordType", "amountMinor"]),
        Index(
            value = ["budgetId", "recordType", "payeeId", "recordDate", "sortOrder", "recordId"],
            orders = [Index.Order.ASC, Index.Order.ASC, Index.Order.ASC, Index.Order.DESC, Index.Order.DESC, Index.Order.ASC],
        ),
        Index(
            value = ["budgetId", "recordType", "recordDate", "sortOrder", "recordId"],
            orders = [Index.Order.ASC, Index.Order.ASC, Index.Order.DESC, Index.Order.DESC, Index.Order.ASC],
        ),
    ],
)
data class BudgetRecordEntity(
    val budgetId: String,
    val recordType: String,
    val recordId: String,
    val remoteJson: String?,
    val remoteRevision: String?,
    val localJson: String?,
    val localDeleted: Boolean,
    val remoteDeleted: Boolean,
    val syncGeneration: String,
    val recordDate: String?,
    val accountId: String?,
    val categoryId: String?,
    val payeeId: String?,
    val amountMinor: Long?,
    val budgetMonth: String?,
    val displayName: String? = null,
    val notes: String? = null,
    val cleared: Boolean? = null,
    val reconciled: Boolean? = null,
    val approved: Boolean? = null,
    val matched: Boolean? = null,
    val transfer: Boolean? = null,
    @ColumnInfo(defaultValue = "0")
    val isParent: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val sortOrder: Double = 0.0,
    val parentId: String? = null,
    @ColumnInfo(defaultValue = "''")
    val searchText: String = foldedNotes(notes),
    @ColumnInfo(defaultValue = "''")
    val searchTags: String = tagColumn(notes),
)

@Entity(
    tableName = "budget_snapshot_records",
    primaryKeys = ["budgetId", "snapshotKey", "recordType", "recordId"],
)
data class BudgetSnapshotRecordEntity(
    val budgetId: String,
    val snapshotKey: String,
    val recordType: String,
    val recordId: String,
    val remoteJson: String,
    val remoteRevision: String,
    val generation: String,
    val recordDate: String?,
    val accountId: String?,
    val categoryId: String?,
    val payeeId: String?,
    val amountMinor: Long?,
    val budgetMonth: String?,
    val displayName: String?,
    val notes: String?,
    val cleared: Boolean?,
    val reconciled: Boolean?,
    val approved: Boolean?,
    val matched: Boolean?,
    val transfer: Boolean?,
    @ColumnInfo(defaultValue = "0")
    val isParent: Boolean = false,
)

@Entity(tableName = "budget_snapshot_progress")
data class BudgetSnapshotProgressEntity(
    @PrimaryKey val budgetId: String,
    val snapshotKey: String,
    val generation: String,
    val cursor: String,
    val expectedGeneration: String?,
    val expectedCursor: String?,
)

data class SearchableBudgetTransaction(
    val recordId: String,
    val recordDate: String?,
    val accountId: String?,
    val categoryId: String?,
    val payeeId: String?,
    val amountMinor: Long?,
    val notes: String?,
    val cleared: Boolean?,
    val reconciled: Boolean?,
    val approved: Boolean?,
    val matched: Boolean?,
    val transfer: Boolean?,
    val isParent: Boolean = false,
    /** A split's own body, for the parts it lists; null for anything else. */
    val splitJson: String? = null,
    /** The parent transaction id when this row is a split line. */
    val parentId: String? = null,
)

/** How many transactions of [payeeId] carry the bank text [importedPayee]. */
data class ImportedTextCount(
    val payeeId: String,
    val importedPayee: String,
    val total: Int,
)

/** The fields of a selected transaction the bulk actions look at, read without the row's JSON. */
data class ActivitySelectionRow(
    val recordId: String,
    val amountMinor: Long,
    val cleared: Boolean,
    val reconciled: Boolean,
    val notes: String,
)

/** What came in and went out of the transactions of one month, and how many there were. */
data class ActivityMonthSums(
    val inflow: Long,
    val outflow: Long,
    val total: Int,
)

data class AccountBalanceAggregate(
    val accountId: String,
    val amountMinor: Long,
)

data class CreatedRecordIdRow(
    val recordId: String,
    val action: String,
    val createdId: String,
)

data class RemoteBudgetRecordKey(
    val recordType: String,
    val recordId: String,
)

@Entity(tableName = "budget_sync_state")
data class BudgetSyncStateEntity(
    @PrimaryKey val budgetId: String,
    val generation: String,
    val cursor: String?,
    val status: String,
    val lastAttemptAtEpochMs: Long?,
    val lastSyncedAtEpochMs: Long?,
    val lastErrorCode: String?,
)

@Entity(tableName = "app_preferences")
data class AppPreferenceEntity(
    @PrimaryKey val name: String,
    val value: String,
)

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["budgetId", "status", "createdAtEpochMs"]),
        Index(value = ["budgetId", "recordType", "recordId", "status"]),
        Index(value = ["serverOperationId"], unique = true),
    ],
)
data class OutboxOperationEntity(
    @PrimaryKey val operationId: String,
    val idempotencyKey: String,
    val budgetId: String,
    val recordType: String,
    val recordId: String,
    val action: String,
    val baseRevision: String?,
    val baseSnapshotJson: String?,
    val patchJson: String,
    val optimisticJson: String?,
    val optimisticRecordDate: String?,
    val optimisticAccountId: String?,
    val optimisticCategoryId: String?,
    val optimisticPayeeId: String?,
    val optimisticAmountMinor: Long?,
    val optimisticBudgetMonth: String?,
    val status: String,
    val attemptCount: Int,
    val serverOperationId: String?,
    val lastErrorCode: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val appliedAtEpochMs: Long? = null,
)
