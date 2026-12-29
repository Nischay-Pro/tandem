package app.tandemforactual.data.store

import androidx.room3.useReaderConnection
import androidx.sqlite.SQLiteStatement
import app.tandemforactual.data.counting.CountedTransaction
import app.tandemforactual.data.counting.RowReader
import app.tandemforactual.data.planning.ChargeRow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.serialization.json.JsonObject

internal const val VISIBLE_TRANSACTIONS =
    """FROM budget_records
    WHERE budgetId = ? AND recordType = 'transaction' AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))"""
internal const val IN_ORDER = "ORDER BY recordDate DESC, sortOrder DESC, recordId ASC"
private const val COUNTED_ROWS =
    """SELECT recordId, recordDate, accountId, categoryId, payeeId, amountMinor, isParent, parentId $VISIBLE_TRANSACTIONS
      AND (? IS NULL OR recordDate >= ?) $IN_ORDER"""
private const val CHARGE_ROWS =
    """SELECT payeeId, recordDate, amountMinor $VISIBLE_TRANSACTIONS
      AND amountMinor < 0 AND (transfer IS NULL OR transfer = 0) AND isParent = 0
      AND payeeId IS NOT NULL AND recordDate IS NOT NULL $IN_ORDER"""
private const val ID_COLUMN = 0
private const val DATE_COLUMN = 1
private const val ACCOUNT_COLUMN = 2
private const val CATEGORY_COLUMN = 3
private const val PAYEE_COLUMN = 4
private const val AMOUNT_COLUMN = 5
private const val PARENT_COLUMN = 6
private const val SPLIT_PARENT_COLUMN = 7
private const val CHARGE_PAYEE_COLUMN = 0
private const val CHARGE_DATE_COLUMN = 1
private const val CHARGE_AMOUNT_COLUMN = 2

/**
 * The transactions of [budgetId] on or after [fromDate] (all of them when null) as counting reads them, in the order
 * [LocalBudgetRepository.findRecords] lists them, each read from the database straight into its counted form. Repeated
 * dates and ids are held once.
 */
internal suspend fun LocalBudgetRepository.readCountedTransactions(
    budgetId: String,
    payees: List<JsonObject>,
    fromDate: String?,
    isCurrent: () -> Boolean = { true },
): List<CountedTransaction> {
    val reader = RowReader(payees)
    val counted = ArrayList<CountedTransaction>()
    val pool = HashMap<String, String>()

    fun SQLiteStatement.shared(column: Int): String? = textOrNull(column)?.let { pool.getOrPut(it) { it } }
    streamRows(COUNTED_ROWS, listOf(budgetId, fromDate, fromDate)) { row ->
        if (!isCurrent()) throw RepositoryReplaced()
        reader
            .read(
                row.getText(ID_COLUMN),
                row.shared(DATE_COLUMN),
                row.shared(ACCOUNT_COLUMN),
                row.shared(CATEGORY_COLUMN),
                row.shared(PAYEE_COLUMN),
                row.takeUnless { it.isNull(AMOUNT_COLUMN) }?.getLong(AMOUNT_COLUMN),
                row.getLong(PARENT_COLUMN) != 0L,
                row.shared(SPLIT_PARENT_COLUMN),
            )?.let(counted::add)
    }
    return counted
}

/** What finding recurring charges reads of [budgetId]: each visible spending row of a payee, as payee, date and amount. */
internal suspend fun LocalBudgetRepository.readChargeRows(budgetId: String): List<ChargeRow> {
    val charges = ArrayList<ChargeRow>()
    streamRows(CHARGE_ROWS, listOf(budgetId)) { row ->
        charges += ChargeRow(row.getText(CHARGE_PAYEE_COLUMN), row.getText(CHARGE_DATE_COLUMN), row.getLong(CHARGE_AMOUNT_COLUMN))
    }
    return charges
}

/** Thrown inside a read to stop it when the repository it reads is no longer the one in use. */
internal class RepositoryReplaced : RuntimeException("The repository being read was replaced")

internal suspend fun LocalBudgetRepository.streamRows(
    sql: String,
    binds: List<String?>,
    action: (SQLiteStatement) -> Unit,
) {
    val reading = currentCoroutineContext().job
    database.useReaderConnection { connection ->
        connection.usePrepared(sql) { statement ->
            binds.forEachIndexed { index, bind -> if (bind == null) statement.bindNull(index + 1) else statement.bindText(index + 1, bind) }
            while (statement.step()) {
                reading.ensureActive()
                action(statement)
            }
        }
    }
}
