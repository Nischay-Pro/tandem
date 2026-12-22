package app.tandemforactual.data.queued

import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A budget's [edits] still waiting to sync, read as Actual reads the budget once they do, the one model every surface
 * reads them by. [groupOf] is each category's group, which decides what a group delete takes. A deleted category's rows
 * go to its transfer category, as Actual's category mapping sends them, and a category deleted without one keeps rows
 * that count nowhere. Months read as the budget screen's month walk reads them, with [activity], what waiting transaction
 * changes add to each month's spending.
 */
data class WaitingEdits(
    val edits: List<QueuedBudgetEdit> = emptyList(),
    val groupOf: Map<String, String> = emptyMap(),
    val activity: WaitingActivity = WaitingActivity(),
) {
    private val queued = edits.withoutUndoneDeletes()
    val categoryIds: Set<String> = deletedCategoryIds(queued, groupOf)
    val groupIds: Set<String> = queued.filter { it.kind == QueuedEditKind.DELETE_CATEGORY_GROUP }.mapTo(HashSet()) { it.itemId }
    val transfers: Map<String, String> = pendingCategoryTransfers(queued, groupOf)
    private val none = categoryIds.isEmpty() && groupIds.isEmpty()

    /** [rows] with each deleted category's rows in its transfer category. */
    fun rows(rows: List<SearchableBudgetTransaction>): List<SearchableBudgetTransaction> =
        if (transfers.isEmpty()) rows else rows.map { row -> transfers[row.categoryId]?.let { row.copy(categoryId = it) } ?: row }

    /** [book] with the deleted categories and groups gone and their rows moved as [rows] moves them. */
    fun book(book: CountingBook): CountingBook =
        if (none) {
            book
        } else {
            book.copy(
                categories = book.categories - categoryIds,
                transactions = book.transactions.map { tx -> transfers[tx.categoryId]?.let { tx.copy(categoryId = it) } ?: tx },
                groupIds = book.groupIds - groupIds,
            )
        }

    /** Stored transaction [bodies] with their category moved as [rows] moves it. */
    fun transactionBodies(bodies: List<JsonObject>): List<JsonObject> =
        if (transfers.isEmpty()) {
            bodies
        } else {
            bodies.map { body ->
                transfers[body.raw(CATEGORY_FIELD)]?.let { JsonObject(body + (CATEGORY_FIELD to JsonPrimitive(it))) } ?: body
            }
        }

    /** Stored category [bodies] without the deleted ones. */
    fun categoryBodies(bodies: List<JsonObject>): List<JsonObject> =
        if (none) bodies else bodies.filter { it.raw(ID_FIELD) !in categoryIds }

    /** Stored category group [bodies] without the deleted ones. */
    fun groupBodies(bodies: List<JsonObject>): List<JsonObject> = if (none) bodies else bodies.filter { it.raw(ID_FIELD) !in groupIds }

    /**
     * Only the deletes still standing once the edits sync, all that [book], [rows] and the bodies read, so what counts
     * transactions changes only when they do.
     */
    fun deletes(): WaitingEdits = WaitingEdits(queued.filter { it.kind in deleteKinds }, if (groupIds.isEmpty()) emptyMap() else groupOf)

    /** Budget [months], by id, as [queuedMonths] reads them once the edits sync, oldest first. */
    fun months(months: List<Pair<String, JsonObject>>): List<Pair<String, JsonObject>> = queuedMonths(months, edits, activity)
}

/** [groupOf] with the groups [edits] move categories to and put new categories in. */
fun waitingGroupOf(
    groupOf: Map<String, String>,
    edits: List<QueuedBudgetEdit>,
): Map<String, String> = groupOf + edits.filter { it.kind in groupedKinds }.mapNotNull { edit -> edit.groupId?.let { edit.itemId to it } }

private val groupedKinds =
    setOf(QueuedEditKind.CREATE_CATEGORY, QueuedEditKind.REFRESH_CATEGORY_CREATE, QueuedEditKind.MOVE_CATEGORY_TO_GROUP)

/**
 * Whether figures leave out an edit named [action] while it's held for review: one that changes a month's amounts. The
 * synced amounts may already include it, so counting it could count it twice.
 */
fun leftOutWhileHeld(action: String): Boolean = queuedEditKind(action) in amountKinds

/**
 * Whether figures count a waiting change named [action] in [status]: one on its way to Actual, or one held for review
 * that isn't [leftOutWhileHeld]. A rejected change never counts, as Actual won't apply it.
 */
fun countedWhileWaiting(
    status: String,
    action: String,
): Boolean = status in SENDING_STATUSES || (status in HELD_STATUSES && !leftOutWhileHeld(action))

internal val SENDING_STATUSES = setOf("queued", "sending")

internal val HELD_STATUSES = setOf("uncertain", "conflict")

private val amountKinds =
    setOf(
        QueuedEditKind.SET_CATEGORY_AMOUNT,
        QueuedEditKind.SET_CATEGORY_CARRYOVER,
        QueuedEditKind.APPLY_BUDGET_TEMPLATE,
        QueuedEditKind.APPLY_GOAL_TEMPLATES,
        QueuedEditKind.COPY_BUDGET_MONTH,
        QueuedEditKind.MOVE_BUDGET_MONEY,
        QueuedEditKind.HOLD_BUDGET_NEXT_MONTH,
        QueuedEditKind.RESET_BUDGET_HOLD,
        QueuedEditKind.RESET_INCOME_CARRYOVER,
    )
