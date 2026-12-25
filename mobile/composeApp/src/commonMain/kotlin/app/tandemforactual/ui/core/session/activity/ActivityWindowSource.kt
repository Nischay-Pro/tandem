package app.tandemforactual.ui.core.session.activity

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.ActivityPayeeGroup
import app.tandemforactual.data.store.ActivityPayeeRow
import app.tandemforactual.data.store.ActivityWindowOrder
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.activityPayeeGroups
import app.tandemforactual.data.store.findActivityPayeeIds
import app.tandemforactual.data.store.findActivityPayeeWindow
import app.tandemforactual.data.store.findActivityPayeeWindowBefore
import app.tandemforactual.data.store.findActivityWindow
import app.tandemforactual.data.store.findActivityWindowAtDate
import app.tandemforactual.data.store.findActivityWindowBefore
import app.tandemforactual.ui.core.search.ActivitySortOrder

/** A listed row and, when the list is by payee name, the group of equal names it is in. */
internal class WindowEntry(
    val group: Int,
    val row: BudgetRecordEntity,
)

/** What the Activity list shows: its order, the account it is limited to and the name shown for a payee. */
internal class ActivityWindowRequest(
    val order: ActivitySortOrder,
    val accountId: String? = null,
    val payeeName: (String?) -> String = { it.orEmpty() },
)

/** Where a window opens: at the top, at a day, or on a transaction. */
internal sealed interface WindowStart {
    data object Top : WindowStart

    data class AtDate(
        val dateIso: String,
    ) : WindowStart

    data class AtRecord(
        val recordId: String,
    ) : WindowStart
}

internal fun ActivitySortOrder.windowOrder(): ActivityWindowOrder? =
    when (this) {
        ActivitySortOrder.NEWEST_FIRST -> ActivityWindowOrder.NEWEST_FIRST
        ActivitySortOrder.OLDEST_FIRST -> ActivityWindowOrder.OLDEST_FIRST
        ActivitySortOrder.AMOUNT_HIGH_TO_LOW -> ActivityWindowOrder.LARGEST_FIRST
        ActivitySortOrder.AMOUNT_LOW_TO_HIGH -> ActivityWindowOrder.SMALLEST_FIRST
        ActivitySortOrder.PAYEE_A_TO_Z -> null
    }

/** Reads windows of one list from the database; a list by payee name reads group by group. */
internal class ActivityWindowSource private constructor(
    private val repository: LocalBudgetRepository,
    private val budgetId: String,
    private val accountId: String?,
    private val order: ActivityWindowOrder?,
    private val groups: List<ActivityPayeeGroup>,
) {
    suspend fun after(
        last: WindowEntry?,
        limit: Int,
    ): List<WindowEntry> =
        if (order == null) {
            val from = last?.let { ActivityPayeeRow(it.group, it.row) }
            repository.findActivityPayeeWindow(budgetId, groups, limit, from, accountId).map { WindowEntry(it.group, it.row) }
        } else {
            repository.findActivityWindow(budgetId, order, limit, last?.row, accountId).map { WindowEntry(0, it) }
        }

    suspend fun before(
        first: WindowEntry,
        limit: Int,
    ): List<WindowEntry> =
        if (order == null) {
            val from = ActivityPayeeRow(first.group, first.row)
            repository.findActivityPayeeWindowBefore(budgetId, groups, limit, from, accountId).map { WindowEntry(it.group, it.row) }
        } else {
            repository.findActivityWindowBefore(budgetId, order, limit, first.row, accountId).map { WindowEntry(0, it) }
        }

    /** The rows of [dateIso] and after it, or null when the order is not by date. */
    suspend fun atDate(
        dateIso: String,
        limit: Int,
    ): List<WindowEntry>? =
        order?.takeIf { it == ActivityWindowOrder.NEWEST_FIRST || it == ActivityWindowOrder.OLDEST_FIRST }?.let {
            repository.findActivityWindowAtDate(budgetId, it, dateIso, limit, accountId).map { row -> WindowEntry(0, row) }
        }

    fun entry(row: BudgetRecordEntity): WindowEntry =
        WindowEntry(if (order == null) groups.indexOfFirst { it.holds(row.payeeId) }.coerceAtLeast(0) else 0, row)

    companion object {
        suspend fun open(
            repository: LocalBudgetRepository,
            budgetId: String,
            request: ActivityWindowRequest,
        ): ActivityWindowSource {
            val order = request.order.windowOrder()
            val groups =
                if (order == null) {
                    activityPayeeGroups(repository.findActivityPayeeIds(budgetId), request.payeeName)
                } else {
                    emptyList()
                }
            return ActivityWindowSource(repository, budgetId, request.accountId, order, groups)
        }
    }
}

private fun ActivityPayeeGroup.holds(payeeId: String?): Boolean = if (payeeId == null) noPayee else payeeId in payeeIds
