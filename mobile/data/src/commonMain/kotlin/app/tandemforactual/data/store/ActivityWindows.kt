package app.tandemforactual.data.store

import app.tandemforactual.data.database.ActivityMonthSums
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.math.abs

private const val MAX_WINDOW_ROWS = 200
private const val MONTH_ID_LENGTH = 7
private const val DECEMBER = 12
internal const val AFTER_ANY_DATE = "\uFFFF"
internal const val BEFORE_ANY_DATE = ""
private val monthIdPattern = Regex("\\d{4}-\\d{2}")

/** How the Activity list is ordered; a window of it is read from the database around a row. */
enum class ActivityWindowOrder(
    internal val amountSign: Int,
) {
    NEWEST_FIRST(0),
    OLDEST_FIRST(0),
    LARGEST_FIRST(-1),
    SMALLEST_FIRST(1),
    ;

    internal val byDate: Boolean get() = amountSign == 0
}

/** The [limit] rows that follow [after] in [order], or the first rows when it is null; split parents are never listed. */
suspend fun LocalBudgetRepository.findActivityWindow(
    budgetId: String,
    order: ActivityWindowOrder,
    limit: Int,
    after: BudgetRecordEntity? = null,
    accountId: String? = null,
): List<BudgetRecordEntity> {
    requireWindow(budgetId, limit)
    return when {
        order == ActivityWindowOrder.NEWEST_FIRST -> readOlder(budgetId, accountId, after, limit)
        order == ActivityWindowOrder.OLDEST_FIRST -> readNewer(budgetId, accountId, after, limit)
        else -> readAmount(budgetId, order, accountId, after, limit, forward = true)
    }
}

/** The [limit] rows just above [before] in [order], in the order they are listed. */
suspend fun LocalBudgetRepository.findActivityWindowBefore(
    budgetId: String,
    order: ActivityWindowOrder,
    limit: Int,
    before: BudgetRecordEntity,
    accountId: String?,
): List<BudgetRecordEntity> {
    requireWindow(budgetId, limit)
    return when {
        order == ActivityWindowOrder.NEWEST_FIRST -> readNewer(budgetId, accountId, before, limit).asReversed()
        order == ActivityWindowOrder.OLDEST_FIRST -> readOlder(budgetId, accountId, before, limit).asReversed()
        else -> readAmount(budgetId, order, accountId, before, limit, forward = false).asReversed()
    }
}

/** The first [limit] rows of [date] and after it in a date order: older days for newest first, newer for oldest first. */
suspend fun LocalBudgetRepository.findActivityWindowAtDate(
    budgetId: String,
    order: ActivityWindowOrder,
    date: String,
    limit: Int,
    accountId: String? = null,
): List<BudgetRecordEntity> {
    require(order.byDate) { "a date can only open a date order" }
    requireWindow(budgetId, limit)
    if (order == ActivityWindowOrder.OLDEST_FIRST) {
        return readDated(budgetId, accountId, older = false, date, -Double.MAX_VALUE, "", limit)
    }
    val dated = readDated(budgetId, accountId, older = true, date, Double.MAX_VALUE, "", limit)
    val undated =
        if (dated.size < limit) {
            database.budgetRecordDao().findUndatedOlder(budgetId, accountId, Double.MAX_VALUE, "", limit - dated.size)
        } else {
            emptyList()
        }
    return dated + undated
}

private fun LocalBudgetRepository.requireWindow(
    budgetId: String,
    limit: Int,
) {
    requireIdentifier(budgetId, "budgetId")
    require(limit in 1..MAX_WINDOW_ROWS) { "limit must be between 1 and $MAX_WINDOW_ROWS" }
}

/** Rows after [row] in newest first order, nearest first: the dated rows, then the undated ones. */
private suspend fun LocalBudgetRepository.readOlder(
    budgetId: String,
    accountId: String?,
    row: BudgetRecordEntity?,
    limit: Int,
): List<BudgetRecordEntity> {
    val undatedRow = row?.takeIf { it.recordDate == null }
    val dated =
        if (undatedRow != null) {
            emptyList()
        } else {
            val date = row?.recordDate ?: AFTER_ANY_DATE
            readDated(budgetId, accountId, older = true, date, row?.sortOrder ?: 0.0, row?.recordId.orEmpty(), limit)
        }
    if (dated.size == limit) return dated
    val sortOrder = undatedRow?.sortOrder ?: Double.MAX_VALUE
    val rest = limit - dated.size
    return dated + database.budgetRecordDao().findUndatedOlder(budgetId, accountId, sortOrder, undatedRow?.recordId.orEmpty(), rest)
}

/** Rows before [row] in newest first order, nearest first: the undated rows, then the dated ones from the oldest up. */
private suspend fun LocalBudgetRepository.readNewer(
    budgetId: String,
    accountId: String?,
    row: BudgetRecordEntity?,
    limit: Int,
): List<BudgetRecordEntity> {
    val datedRow = row?.takeIf { it.recordDate != null }
    val undated =
        if (datedRow != null) {
            emptyList()
        } else {
            val sortOrder = row?.sortOrder ?: -Double.MAX_VALUE
            database.budgetRecordDao().findUndatedNewer(budgetId, accountId, sortOrder, row?.recordId ?: AFTER_ANY_DATE, limit)
        }
    if (undated.size == limit) return undated
    val date = datedRow?.recordDate ?: BEFORE_ANY_DATE
    val sortOrder = datedRow?.sortOrder ?: 0.0
    val dated = readDated(budgetId, accountId, older = false, date, sortOrder, datedRow?.recordId.orEmpty(), limit - undated.size)
    return undated + dated
}

private suspend fun LocalBudgetRepository.readDated(
    budgetId: String,
    accountId: String?,
    older: Boolean,
    date: String,
    sortOrder: Double,
    id: String,
    limit: Int,
): List<BudgetRecordEntity> {
    val dao = database.budgetRecordDao()
    return when {
        accountId == null && older -> dao.findDatedOlder(budgetId, date, sortOrder, id, limit)
        accountId == null -> dao.findDatedNewer(budgetId, date, sortOrder, id, limit)
        older -> dao.findDatedOlderInAccount(budgetId, accountId, date, sortOrder, id, limit)
        else -> dao.findDatedNewerInAccount(budgetId, accountId, date, sortOrder, id, limit)
    }
}

private suspend fun LocalBudgetRepository.readAmount(
    budgetId: String,
    order: ActivityWindowOrder,
    accountId: String?,
    row: BudgetRecordEntity?,
    limit: Int,
    forward: Boolean,
): List<BudgetRecordEntity> {
    val dao = database.budgetRecordDao()
    val largest = order == ActivityWindowOrder.LARGEST_FIRST
    val key = row?.let { abs(it.amountMinor ?: 0L) } ?: if (largest == forward) Long.MAX_VALUE else 0L
    val date = row?.recordDate
    val sortOrder = row?.sortOrder ?: 0.0
    val id = row?.recordId.orEmpty()
    val has = row != null
    return when {
        largest && forward -> dao.findLargestForward(budgetId, accountId, has, key, date, sortOrder, id, limit)
        largest -> dao.findLargestBackward(budgetId, accountId, has, key, date, sortOrder, id, limit)
        forward -> dao.findSmallestForward(budgetId, accountId, has, key, date, sortOrder, id, limit)
        else -> dao.findSmallestBackward(budgetId, accountId, has, key, date, sortOrder, id, limit)
    }
}

/**
 * What the account's rows listed above [row] in newest first order add up to, counting a split once, by its own total,
 * at its last listed part (Actual never has a part in another account than its split). It costs the rows above [row], so
 * read it once as an anchor and derive the following balances from the rows loaded; nothing above costs no sum at all.
 * An account's balance minus it is the balance after [row].
 */
suspend fun LocalBudgetRepository.activityBalanceBefore(
    budgetId: String,
    accountId: String,
    row: BudgetRecordEntity?,
): Long {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(accountId, "accountId")
    if (row == null || readNewer(budgetId, accountId, row, 1).isEmpty()) return 0L
    val dao = database.budgetRecordDao()
    val date = row.recordDate
    return if (date == null) {
        dao.sumPlainAmountsNewerThanUndated(budgetId, accountId, row.sortOrder, row.recordId) +
            dao.sumSplitTotalsNewerThanUndated(budgetId, accountId, row.sortOrder, row.recordId)
    } else {
        dao.sumPlainAmountsNewerThanDated(budgetId, accountId, date, row.sortOrder, row.recordId) +
            dao.sumSplitTotalsNewerThanDated(budgetId, accountId, date, row.sortOrder, row.recordId)
    }
}

/** The money in and out of [monthId] ("2026-10") across the budget, or one account. */
suspend fun LocalBudgetRepository.activityMonthSums(
    budgetId: String,
    monthId: String,
    accountId: String? = null,
): ActivityMonthSums {
    requireIdentifier(budgetId, "budgetId")
    require(monthId.length == MONTH_ID_LENGTH && monthIdPattern.matches(monthId)) { "monthId must look like 2026-10" }
    val year = monthId.take(4).toInt()
    val month = monthId.takeLast(2).toInt()
    val next = if (month == DECEMBER) "${year + 1}-01" else "$year-${(month + 1).toString().padStart(2, '0')}"
    return database.budgetRecordDao().sumMonthAmounts(budgetId, accountId, "$monthId-01", "$next-01")
}

/** How many rows Activity lists, for the budget or one account. */
suspend fun LocalBudgetRepository.countActivityRows(
    budgetId: String,
    accountId: String?,
): Long {
    requireIdentifier(budgetId, "budgetId")
    return database.budgetRecordDao().countActivityRows(budgetId, accountId)
}
