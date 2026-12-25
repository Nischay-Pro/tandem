package app.tandemforactual.data.store

import androidx.room3.useReaderConnection
import androidx.sqlite.SQLiteStatement
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.job

private const val MAX_TRANSACTION_PAGE = 200
private const val MAX_CURSOR_DATE_LENGTH = 32
private const val ID_COLUMN = 0
private const val LOCAL_COLUMN = 1
private const val REMOTE_COLUMN = 2
private const val PARENT_COLUMN = 3
private const val TRANSFER_COLUMN = 4
private const val VISIBLE_RECORDS =
    """SELECT recordId, localJson, remoteJson, isParent, transfer FROM budget_records
    WHERE budgetId = ? AND recordType = ? AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC"""

suspend fun LocalBudgetRepository.findRecords(
    budgetId: String,
    recordType: String,
    accountId: String? = null,
    categoryId: String? = null,
    payeeId: String? = null,
    fromDate: String? = null,
    throughDate: String? = null,
): List<BudgetRecordEntity> {
    val dao = database.budgetRecordDao()
    return when {
        accountId != null -> {
            dao.findVisibleForAccount(budgetId, recordType, accountId, categoryId, payeeId, fromDate, throughDate)
        }

        categoryId != null -> {
            dao.findVisibleForCategory(budgetId, recordType, categoryId, payeeId, fromDate, throughDate)
        }

        payeeId != null -> {
            dao.findVisibleForPayee(budgetId, recordType, payeeId, fromDate, throughDate)
        }

        fromDate != null || throughDate != null -> {
            dao.findVisibleFrom(budgetId, recordType, fromDate.orEmpty(), throughDate)
        }

        else -> {
            dao.findAllVisible(budgetId, recordType)
        }
    }
}

/** The parts of a visible record a streaming read hands over, as [findRecords] would list it. */
class VisibleRecord(
    val recordId: String,
    val localJson: String?,
    val remoteJson: String?,
    val isParent: Boolean,
    val transfer: Boolean?,
)

/**
 * [action] on every visible [recordType] record of [budgetId], in the order [findRecords] lists them. One statement
 * reads them all, so what [action] sees is one consistent state, and only one record is held at a time. Cancelling
 * stops the read at the next record and an exception ends it; either way the connection is released.
 */
suspend fun LocalBudgetRepository.forEachVisibleRecord(
    budgetId: String,
    recordType: String,
    action: (VisibleRecord) -> Unit,
) {
    val reading = currentCoroutineContext().job
    database.useReaderConnection { connection ->
        connection.usePrepared(VISIBLE_RECORDS) { statement ->
            statement.bindText(1, budgetId)
            statement.bindText(2, recordType)
            while (statement.step()) {
                reading.ensureActive()
                action(
                    VisibleRecord(
                        statement.getText(ID_COLUMN),
                        statement.textOrNull(LOCAL_COLUMN),
                        statement.textOrNull(REMOTE_COLUMN),
                        statement.getLong(PARENT_COLUMN) != 0L,
                        statement.takeUnless { it.isNull(TRANSFER_COLUMN) }?.let { it.getLong(TRANSFER_COLUMN) != 0L },
                    ),
                )
            }
        }
    }
}

/** The text in [column], or null. Asks first, because Android's driver throws when it reads a missing text. */
internal fun SQLiteStatement.textOrNull(column: Int): String? = if (isNull(column)) null else getText(column)

suspend fun LocalBudgetRepository.findRecordsByIds(
    budgetId: String,
    recordType: String,
    recordIds: Collection<String>,
): List<BudgetRecordEntity> {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(recordType, "recordType")
    val ids = recordIds.distinct()
    ids.forEach { requireIdentifier(it, "recordId") }
    if (ids.isEmpty()) return emptyList()
    return ids.chunked(QUERY_ID_CHUNK).flatMap { chunk ->
        database.budgetRecordDao().findVisibleByIds(budgetId, recordType, chunk)
    }
}

suspend fun LocalBudgetRepository.findRecordIds(
    budgetId: String,
    recordType: String,
): List<String> {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(recordType, "recordType")
    return database.budgetRecordDao().findVisibleRecordIds(budgetId, recordType)
}

suspend fun LocalBudgetRepository.findRecentRecords(
    budgetId: String,
    recordType: String,
    limit: Int,
): List<BudgetRecordEntity> {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(recordType, "recordType")
    require(limit in 1..MAX_RECENT_RECORDS) { "limit must be between 1 and $MAX_RECENT_RECORDS" }
    return database.budgetRecordDao().findRecentVisible(budgetId, recordType, limit)
}

suspend fun LocalBudgetRepository.findTransactionPage(
    budgetId: String,
    cursorDate: String? = null,
    cursorId: String = "",
    limit: Int = 50,
    cursorSortOrder: Double = 0.0,
): List<BudgetRecordEntity> {
    requireIdentifier(budgetId, "budgetId")
    require(limit in 1..MAX_TRANSACTION_PAGE) { "limit must be between 1 and $MAX_TRANSACTION_PAGE" }
    if (cursorDate != null) require(cursorDate.length <= MAX_CURSOR_DATE_LENGTH) { "cursorDate is too long" }
    if (cursorId.isNotEmpty()) requireIdentifier(cursorId, "cursorId")
    val dao = database.budgetRecordDao()
    return when {
        cursorId.isEmpty() -> {
            dao.findRecentVisible(budgetId, "transaction", limit)
        }

        cursorDate == null -> {
            dao.findUndatedTransactionPage(budgetId, cursorId, limit)
        }

        else -> {
            val dated = dao.findDatedTransactionPage(budgetId, cursorDate, cursorSortOrder, cursorId, limit)
            if (dated.size < limit) dated + dao.findUndatedTransactionPage(budgetId, "", limit - dated.size) else dated
        }
    }
}

suspend fun LocalBudgetRepository.countVisibleRecords(
    budgetId: String,
    recordType: String,
): Long {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(recordType, "recordType")
    return database.budgetRecordDao().countVisible(budgetId, recordType)
}

suspend fun LocalBudgetRepository.findRecord(
    budgetId: String,
    recordType: String,
    recordId: String,
): BudgetRecordEntity? = database.budgetRecordDao().find(budgetId, recordType, recordId)

/** A record's row as stored, one deleted here or in Actual included. */
fun LocalBudgetRepository.observeStoredRecord(
    budgetId: String,
    recordType: String,
    recordId: String,
): Flow<BudgetRecordEntity?> = database.budgetRecordDao().observeStored(budgetId, recordType, recordId).stabilized()
