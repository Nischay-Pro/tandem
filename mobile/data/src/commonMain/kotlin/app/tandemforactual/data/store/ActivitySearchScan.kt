package app.tandemforactual.data.store

import androidx.room3.useReaderConnection
import androidx.sqlite.SQLiteStatement
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** How many rows one statement of a search looks at, so no read holds the database for long. */
const val ACTIVITY_SEARCH_STEP = 20_000

private const val VISIBLE =
    "budgetId = ? AND recordType = 'transaction' AND localDeleted = 0 " +
        "AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))"
private const val SEARCHED_COLUMNS =
    "budgetId, isParent, recordId, recordDate, sortOrder, payeeId, accountId, categoryId, amountMinor, notes, searchText, searchTags, " +
        "cleared, reconciled, approved, matched, transfer"
private const val KIND_COLUMN = 0
private const val ID_COLUMN = 1
private const val DATE_COLUMN = 2
private const val ORDER_COLUMN = 3

/** Where a search has got to in the list: the row it stopped at, whose date is null for an undated one. */
data class ActivityScanKey(
    val recordDate: String?,
    val sortOrder: Double,
    val recordId: String,
)

/** Rows a search found, in the order it read them, and where to go on from; [next] is null when nothing is left to read. */
class ActivitySearchPage(
    val rows: List<BudgetRecordEntity>,
    val next: ActivityScanKey?,
)

private class Step(
    val matches: List<ActivityScanKey>,
    val last: ActivityScanKey?,
)

private data class Shape(
    val keyset: String,
    val order: String,
)

private val DATED_OLDER =
    Shape(
        "recordDate IS NOT NULL AND recordDate <= ? AND NOT (recordDate = ? AND (sortOrder > ? OR (sortOrder = ? AND recordId <= ?)))",
        "recordDate DESC, sortOrder DESC, recordId ASC",
    )
private val DATED_NEWER =
    Shape(
        "recordDate IS NOT NULL AND recordDate >= ? AND NOT (recordDate = ? AND (sortOrder < ? OR (sortOrder = ? AND recordId >= ?)))",
        "recordDate ASC, sortOrder ASC, recordId DESC",
    )
private val UNDATED_OLDER =
    Shape("recordDate IS NULL AND NOT (sortOrder > ? OR (sortOrder = ? AND recordId <= ?))", "sortOrder DESC, recordId ASC")
private val UNDATED_NEWER =
    Shape("recordDate IS NULL AND NOT (sortOrder < ? OR (sortOrder = ? AND recordId >= ?))", "sortOrder ASC, recordId DESC")

private fun shape(
    dated: Boolean,
    older: Boolean,
): Shape =
    when {
        dated && older -> DATED_OLDER
        dated -> DATED_NEWER
        older -> UNDATED_OLDER
        else -> UNDATED_NEWER
    }

private fun SqlParts.keyset(
    budgetId: String,
    dated: Boolean,
    key: ActivityScanKey,
) {
    text(budgetId)
    if (dated) {
        text(key.recordDate.orEmpty())
        text(key.recordDate.orEmpty())
    }
    real(key.sortOrder)
    real(key.sortOrder)
    text(key.recordId)
}

internal class StepStatement(
    val sql: String,
    val parts: SqlParts,
)

internal fun stepStatement(
    budgetId: String,
    spec: ActivitySearchSpec,
    older: Boolean,
    key: ActivityScanKey,
    size: Int,
    group: ActivityScanGroup? = null,
): StepStatement {
    val dated = key.recordDate != null
    val shape = shape(dated, older)
    val parts = SqlParts(spec.labels)
    val grouped = scanGroupSql(SqlParts(spec.labels), group)
    val scanned = "FROM budget_records${scanGroupHint(group)} WHERE $VISIBLE AND ${shape.keyset}$grouped ORDER BY ${shape.order}"
    val matched = "SELECT 'm', recordId, recordDate, sortOrder FROM (SELECT $SEARCHED_COLUMNS $scanned LIMIT ?) AS s"
    parts.keyset(budgetId, dated, key)
    scanGroupSql(parts, group)
    parts.whole(size.toLong())
    val predicate = spec.predicate(parts)
    val last = "SELECT 'e', recordId, recordDate, sortOrder FROM (SELECT recordId, recordDate, sortOrder $scanned LIMIT 1 OFFSET ?)"
    parts.keyset(budgetId, dated, key)
    scanGroupSql(parts, group)
    parts.whole(size.toLong() - 1)
    return StepStatement("$matched WHERE $predicate UNION ALL $last", parts)
}

private suspend fun LocalBudgetRepository.step(
    budgetId: String,
    spec: ActivitySearchSpec,
    older: Boolean,
    key: ActivityScanKey,
    size: Int,
    group: ActivityScanGroup?,
): Step {
    val statementOf = stepStatement(budgetId, spec, older, key, size, group)
    val matches = mutableListOf<ActivityScanKey>()
    var end: ActivityScanKey? = null
    val reading = currentCoroutineContext()
    database.useReaderConnection { connection ->
        connection.usePrepared(statementOf.sql) { statement ->
            statement.bindAll(statementOf.parts.binds)
            while (statement.step()) {
                reading.ensureActive()
                val found =
                    ActivityScanKey(
                        statement.textOrNull(DATE_COLUMN),
                        statement.getDouble(ORDER_COLUMN),
                        statement.getText(ID_COLUMN),
                    )
                if (statement.getText(KIND_COLUMN) == "m") matches += found else end = found
            }
        }
    }
    return Step(keepCounted(spec, budgetId, matches), end)
}

private fun SQLiteStatement.bindAll(binds: List<SqlBind>) {
    binds.forEachIndexed { index, bind ->
        when (bind) {
            is SqlBind.Text -> bindText(index + 1, bind.value)
            is SqlBind.Whole -> bindLong(index + 1, bind.value)
            is SqlBind.Real -> bindDouble(index + 1, bind.value)
        }
    }
}

/**
 * Up to [wanted] rows the search matches after [after] (the top of the list when null), going to older rows or to newer
 * ones, in the order they are read, with [ACTIVITY_SEARCH_STEP] rows looked at by each statement. Cancelling stops it
 * between statements, and [onStep] is called after each so a screen can say it is still searching. A page that is not full
 * has [ActivitySearchPage.next] null.
 */
suspend fun LocalBudgetRepository.searchActivityPage(
    budgetId: String,
    spec: ActivitySearchSpec,
    older: Boolean,
    wanted: Int,
    after: ActivityScanKey? = null,
    size: Int = ACTIVITY_SEARCH_STEP,
    onStep: suspend () -> Unit = {},
): ActivitySearchPage {
    ensureSearchTextCurrent()
    return readSearchPage(budgetId, spec, older, wanted, after, size, null, onStep)
}

internal suspend fun LocalBudgetRepository.readSearchPage(
    budgetId: String,
    spec: ActivitySearchSpec,
    older: Boolean,
    wanted: Int,
    after: ActivityScanKey?,
    size: Int,
    group: ActivityScanGroup?,
    onStep: suspend () -> Unit = {},
): ActivitySearchPage {
    require(wanted > 0 && size > 0) { "a search needs a positive page and step" }
    val keys = mutableListOf<ActivityScanKey>()
    var key: ActivityScanKey? = after ?: firstKey(older)
    while (key != null && keys.size <= wanted) {
        currentCoroutineContext().ensureActive()
        val read = step(budgetId, spec, older, key, size, group)
        keys += read.matches.take(wanted + 1 - keys.size)
        key = read.last ?: afterRun(older, key.recordDate != null)
        if (keys.size <= wanted) onStep()
    }
    val shown = keys.take(wanted)
    val next = shown.lastOrNull()?.takeIf { keys.size > wanted }
    val byId = findRecordsByIds(budgetId, "transaction", shown.map(ActivityScanKey::recordId)).associateBy { it.recordId }
    return ActivitySearchPage(shown.mapNotNull { byId[it.recordId] }, next)
}

/** How many rows the search matches, looked at [ACTIVITY_SEARCH_STEP] rows a statement, with [onStep] told the count so far. */
suspend fun LocalBudgetRepository.countActivitySearch(
    budgetId: String,
    spec: ActivitySearchSpec,
    size: Int = ACTIVITY_SEARCH_STEP,
    onStep: suspend (Long) -> Unit = {},
): Long {
    ensureSearchTextCurrent()
    var counted = 0L
    var key: ActivityScanKey? = firstKey(older = true)
    while (key != null) {
        currentCoroutineContext().ensureActive()
        val read = step(budgetId, spec, older = true, key, size, null)
        counted += read.matches.size
        key = read.last ?: afterRun(older = true, key.recordDate != null)
        onStep(counted)
    }
    return counted
}
