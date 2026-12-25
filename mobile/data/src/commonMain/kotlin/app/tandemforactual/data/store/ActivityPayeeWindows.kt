package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity

private const val MAX_PAYEE_WINDOW_ROWS = 200

/** The payees the budget's transactions name, and whether some name none. */
class ActivityPayeeIds(
    val ids: List<String>,
    val hasNoPayee: Boolean,
)

/** Payees whose shown names compare equal: their transactions are listed together, newest first. */
class ActivityPayeeGroup(
    val payeeIds: List<String>,
    val noPayee: Boolean,
)

/** A listed row and the payee group it is in. */
class ActivityPayeeRow(
    val group: Int,
    val row: BudgetRecordEntity,
)

suspend fun LocalBudgetRepository.findActivityPayeeIds(budgetId: String): ActivityPayeeIds {
    requireIdentifier(budgetId, "budgetId")
    val dao = database.budgetRecordDao()
    return ActivityPayeeIds(dao.findTransactionPayeeIds(budgetId), dao.hasTransactionWithoutPayee(budgetId))
}

/**
 * The payees in the order Activity sorts them by name, ignoring case, with those whose names compare equal in one
 * group. [nameOf] gives the name shown for a payee id, or for no payee when it is null.
 */
fun activityPayeeGroups(
    payees: ActivityPayeeIds,
    nameOf: (String?) -> String,
): List<ActivityPayeeGroup> {
    val noPayee: List<String?> = if (payees.hasNoPayee) listOf(null) else emptyList()
    val named = (payees.ids + noPayee).map { it to nameOf(it) }
    val sorted = named.sortedWith { first, second -> first.second.compareTo(second.second, ignoreCase = true) }
    val groups = mutableListOf<MutableList<Pair<String?, String>>>()
    for (entry in sorted) {
        val last = groups.lastOrNull()
        val sameName = last != null && last.last().second.compareTo(entry.second, ignoreCase = true) == 0
        if (sameName) last?.add(entry) else groups.add(mutableListOf(entry))
    }
    return groups.map { group -> ActivityPayeeGroup(group.mapNotNull { it.first }, group.any { it.first == null }) }
}

/** The [limit] rows that follow [after] with transactions listed by payee name, each payee group newest first. */
suspend fun LocalBudgetRepository.findActivityPayeeWindow(
    budgetId: String,
    groups: List<ActivityPayeeGroup>,
    limit: Int,
    after: ActivityPayeeRow?,
    accountId: String?,
): List<ActivityPayeeRow> {
    requirePayeeWindow(budgetId, limit)
    val found = mutableListOf<ActivityPayeeRow>()
    var group = after?.group ?: 0
    var from = after?.row
    while (group in groups.indices && found.size < limit) {
        val rows = readPayeeGroup(budgetId, groups[group], accountId, from, limit - found.size, older = true)
        found += rows.map { ActivityPayeeRow(group, it) }
        group += 1
        from = null
    }
    return found
}

/** The [limit] rows just above [before], in the order they are listed. */
suspend fun LocalBudgetRepository.findActivityPayeeWindowBefore(
    budgetId: String,
    groups: List<ActivityPayeeGroup>,
    limit: Int,
    before: ActivityPayeeRow,
    accountId: String?,
): List<ActivityPayeeRow> {
    requirePayeeWindow(budgetId, limit)
    val found = mutableListOf<ActivityPayeeRow>()
    var group = before.group
    var from: BudgetRecordEntity? = before.row
    while (group in groups.indices && found.size < limit) {
        val rows = readPayeeGroup(budgetId, groups[group], accountId, from, limit - found.size, older = false)
        found += rows.map { ActivityPayeeRow(group, it) }
        group -= 1
        from = null
    }
    return found.asReversed()
}

private fun LocalBudgetRepository.requirePayeeWindow(
    budgetId: String,
    limit: Int,
) {
    requireIdentifier(budgetId, "budgetId")
    require(limit in 1..MAX_PAYEE_WINDOW_ROWS) { "limit must be between 1 and $MAX_PAYEE_WINDOW_ROWS" }
}

/** The group's rows after [from] (newest first, then undated) when [older], else the rows before it, nearest first. */
private suspend fun LocalBudgetRepository.readPayeeGroup(
    budgetId: String,
    group: ActivityPayeeGroup,
    accountId: String?,
    from: BudgetRecordEntity?,
    limit: Int,
    older: Boolean,
): List<BudgetRecordEntity> {
    val payees: List<String?> = group.payeeIds + if (group.noPayee) listOf(null) else emptyList()
    val perPayee =
        payees.map { payee ->
            val scope = PayeeScope(budgetId, payee, accountId)
            if (older) readPayeeOlder(scope, from, limit) else readPayeeNewer(scope, from, limit)
        }
    val inListOrder = if (older) newestFirst else newestFirst.reversed()
    return perPayee.flatten().sortedWith(inListOrder).take(limit)
}

private class PayeeScope(
    val budgetId: String,
    val payeeId: String?,
    val accountId: String?,
)

private suspend fun LocalBudgetRepository.readPayeeOlder(
    scope: PayeeScope,
    from: BudgetRecordEntity?,
    limit: Int,
): List<BudgetRecordEntity> {
    val dao = database.budgetRecordDao()
    val undatedFrom = from?.takeIf { it.recordDate == null }
    val dated =
        if (undatedFrom != null) {
            emptyList()
        } else {
            val date = from?.recordDate ?: AFTER_ANY_DATE
            val sortOrder = from?.sortOrder ?: 0.0
            with(scope) { dao.findPayeeDatedOlder(budgetId, payeeId, accountId, date, sortOrder, from?.recordId.orEmpty(), limit) }
        }
    if (dated.size == limit) return dated
    val sortOrder = undatedFrom?.sortOrder ?: Double.MAX_VALUE
    val id = undatedFrom?.recordId.orEmpty()
    return dated + with(scope) { dao.findPayeeUndatedOlder(budgetId, payeeId, accountId, sortOrder, id, limit - dated.size) }
}

private suspend fun LocalBudgetRepository.readPayeeNewer(
    scope: PayeeScope,
    from: BudgetRecordEntity?,
    limit: Int,
): List<BudgetRecordEntity> {
    val dao = database.budgetRecordDao()
    val datedFrom = from?.takeIf { it.recordDate != null }
    val undated =
        if (datedFrom != null) {
            emptyList()
        } else {
            val sortOrder = from?.sortOrder ?: -Double.MAX_VALUE
            val id = from?.recordId ?: AFTER_ANY_DATE
            with(scope) { dao.findPayeeUndatedNewer(budgetId, payeeId, accountId, sortOrder, id, limit) }
        }
    if (undated.size == limit) return undated
    val date = datedFrom?.recordDate ?: BEFORE_ANY_DATE
    val sortOrder = datedFrom?.sortOrder ?: 0.0
    val id = datedFrom?.recordId.orEmpty()
    val rest = limit - undated.size
    return undated + with(scope) { dao.findPayeeDatedNewer(budgetId, payeeId, accountId, date, sortOrder, id, rest) }
}

/** Newest first as the list is: later dates first, undated rows last, then the higher sort order, then the id. */
private val newestFirst =
    Comparator<BudgetRecordEntity> { first, second ->
        val byDate =
            when {
                first.recordDate == second.recordDate -> 0
                first.recordDate == null -> 1
                second.recordDate == null -> -1
                else -> second.recordDate.compareTo(first.recordDate)
            }
        val bySortOrder = second.sortOrder.compareTo(first.sortOrder)
        when {
            byDate != 0 -> byDate
            bySortOrder != 0 -> bySortOrder
            else -> first.recordId.compareTo(second.recordId)
        }
    }
