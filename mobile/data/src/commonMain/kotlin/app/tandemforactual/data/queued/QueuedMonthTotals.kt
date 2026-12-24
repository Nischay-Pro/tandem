package app.tandemforactual.data.queued

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A month's summary figures once the queued edits sync; each is null when the synced month doesn't have it.
 * [heldMinor] is what's held for next month, Actual's `buffered-selected`, [heldByHandMinor] the part held by hand and
 * [autoHeldMinor] what income categories hold, Actual's `buffered-auto`, which a hold by hand replaces.
 */
class QueuedMonthTotals(
    val toBudgetMinor: Long?,
    val incomeAvailableMinor: Long?,
    val totalBudgetedMinor: Long?,
    val totalSpentMinor: Long?,
    val totalBalanceMinor: Long?,
    val heldMinor: Long?,
    val heldByHandMinor: Long?,
    val autoHeldMinor: Long,
    val heldPending: Boolean,
    val totalIncomeMinor: Long?,
    val lastMonthOverspentMinor: Long?,
)

/**
 * [month]'s figures with [changes] applied. [assignedDelta] is how much the shown expense categories' budgets change,
 * and [tracking] a tracking budget's change to its totals, which count only shown categories; an envelope budget's
 * totals follow its sheet.
 */
fun queuedMonthTotals(
    month: JsonObject,
    changes: MonthChanges,
    assignedDelta: Long,
    tracking: TotalsChange?,
): QueuedMonthTotals {
    val sheet = changes.totals
    val totals = tracking ?: TotalsChange(sheet.budgetedMinor - assignedDelta, sheet.spentMinor, assignedDelta + sheet.balanceMinor)
    val syncedHeld = month.long(FOR_NEXT_MONTH_FIELD)
    val held = changes.edits.held.takeIf { changes.edits.holdChanged }
    val heldChange = held?.let { (syncedHeld ?: 0L) - it } ?: 0L
    return QueuedMonthTotals(
        toBudgetMinor = month.long(TO_BUDGET_FIELD)?.minus(assignedDelta)?.plus(heldChange + changes.toBudgetMinor),
        incomeAvailableMinor = month.long(INCOME_AVAILABLE_FIELD)?.plus(changes.incomeAvailableMinor),
        totalBudgetedMinor = month.long(TOTAL_BUDGETED_FIELD)?.plus(totals.budgetedMinor),
        totalSpentMinor = month.long(TOTAL_SPENT_FIELD)?.plus(totals.spentMinor),
        totalBalanceMinor = month.long(TOTAL_BALANCE_FIELD)?.plus(totals.balanceMinor),
        heldMinor = held ?: syncedHeld,
        heldByHandMinor = changes.edits.heldByHand.takeIf { changes.edits.holdChanged } ?: month.long(HELD_BY_HAND_FIELD) ?: syncedHeld,
        autoHeldMinor = changes.edits.autoHeld ?: month.autoHeldMinor(),
        heldPending = changes.edits.holdChanged,
        totalIncomeMinor = month.long(TOTAL_INCOME_FIELD)?.plus(changes.totalIncomeMinor),
        lastMonthOverspentMinor = month.long(LAST_MONTH_OVERSPENT_FIELD)?.plus(changes.lastMonthOverspentMinor),
    )
}

/**
 * [this], the synced record of [monthId], as it reads once [edits] and the transaction changes behind [activity] sync,
 * for the surfaces that show a month's figures without the app: each category's budget, spending, balance and rollover,
 * with deleted categories gone, and the month's totals. [history] holds the budget's month records, read only when
 * [monthWalkStart] needs them.
 */
fun JsonObject.withQueuedEdits(
    monthId: String,
    edits: List<QueuedBudgetEdit>,
    history: List<BudgetRecordEntity>,
    activity: WaitingActivity = WaitingActivity(),
): JsonObject {
    if (edits.isEmpty() && !activity.reaches(monthId)) return this
    val envelope = long(TO_BUDGET_FIELD) != null
    val structure = QueuedStructure(edits)
    val walked = walkMonths(history, monthId, this, edits, activity)
    val changes = monthChanges(walked, edits, structure.categories, structure.moves, envelope, activity)
    return QueuedMonthPatch(this, changes, structure, envelope).patched()
}

/**
 * Each of [months], by id, as [withQueuedEdits] reads it once [edits] and [activity] sync, oldest first, in a single walk
 * over them all, for the surfaces that read many months at once.
 */
fun queuedMonths(
    months: List<Pair<String, JsonObject>>,
    edits: List<QueuedBudgetEdit>,
    activity: WaitingActivity = WaitingActivity(),
): List<Pair<String, JsonObject>> {
    val sorted = months.sortedBy { it.first }
    if ((edits.isEmpty() && activity.isEmpty()) || sorted.isEmpty()) return sorted
    val envelope = sorted.last().second.long(TO_BUDGET_FIELD) != null
    val structure = QueuedStructure(edits)
    val changes = eachMonthChanges(sorted, edits, structure.categories, structure.moves, envelope, activity)
    return sorted.zip(changes) { (id, month), change -> id to QueuedMonthPatch(month, change, structure, envelope).patched() }
}

/** New [groups] and [categories], by group, waiting to be created, and the groups queued [moves] put categories in. */
private class QueuedStructure(
    edits: List<QueuedBudgetEdit>,
) {
    val groups = edits.filter { it.kind in groupCreateKinds }.associateBy { it.itemId }
    val categories = edits.groupsOf(categoryCreateKinds)
    val moves = edits.groupsOf(setOf(QueuedEditKind.MOVE_CATEGORY_TO_GROUP))

    /** Whether each category or group is hidden once the queued hides and shows sync; the last one queued counts. */
    val hidden = edits.filter { it.kind in hideKinds }.associate { it.itemId to (it.kind in hidingKinds) }
}

private val hidingKinds = setOf(QueuedEditKind.HIDE_CATEGORY, QueuedEditKind.HIDE_CATEGORY_GROUP)

private val hideKinds = hidingKinds + setOf(QueuedEditKind.SHOW_CATEGORY, QueuedEditKind.SHOW_CATEGORY_GROUP)

internal val groupCreateKinds = setOf(QueuedEditKind.CREATE_CATEGORY_GROUP, QueuedEditKind.REFRESH_CATEGORY_GROUP_CREATE)

private val categoryCreateKinds = setOf(QueuedEditKind.CREATE_CATEGORY, QueuedEditKind.REFRESH_CATEGORY_CREATE)

private fun List<QueuedBudgetEdit>.groupsOf(kinds: Set<QueuedEditKind>): Map<String, String> =
    filter { it.kind in kinds }.mapNotNull { edit -> edit.groupId?.let { edit.itemId to it } }.toMap()

private class QueuedMonthPatch(
    val month: JsonObject,
    val changes: MonthChanges,
    val structure: QueuedStructure,
    val envelope: Boolean,
) {
    private val syncedGroups = month.objects(CATEGORY_GROUPS_FIELD)
    private val syncedIds = syncedGroups.categoryIds()
    private var assignedDelta = 0L

    fun patched(): JsonObject {
        val groups = hiding(placed(syncedGroups.map(::group)))
        if (envelope) assignedDelta += pendingBudgets()
        val totals = queuedMonthTotals(month, changes, assignedDelta, if (envelope) null else trackingChange(groups))
        val figures =
            listOf(
                TO_BUDGET_FIELD to totals.toBudgetMinor,
                INCOME_AVAILABLE_FIELD to totals.incomeAvailableMinor,
                TOTAL_BUDGETED_FIELD to totals.totalBudgetedMinor,
                TOTAL_SPENT_FIELD to totals.totalSpentMinor,
                TOTAL_BALANCE_FIELD to totals.totalBalanceMinor,
                FOR_NEXT_MONTH_FIELD to totals.heldMinor,
                HELD_BY_HAND_FIELD to totals.heldByHandMinor?.takeIf { HELD_BY_HAND_FIELD in month },
                TOTAL_INCOME_FIELD to totals.totalIncomeMinor,
                LAST_MONTH_OVERSPENT_FIELD to totals.lastMonthOverspentMinor,
            ).mapNotNull { (field, value) -> value?.let { field to JsonPrimitive(it) } }
        return JsonObject(month + figures + (CATEGORY_GROUPS_FIELD to JsonArray(groups)))
    }

    fun pendingBudgets(): Long =
        changes.edits.merged
            .filterKeys { it !in syncedIds && it !in changes.deleted }
            .entries
            .sumOf { (id, amount) -> amount - (changes.incoming[id]?.assignedMinor ?: 0L) }

    fun group(group: JsonObject): JsonObject {
        val income = group.isIncomeGroup() == true
        val left = group.objects(CATEGORIES_FIELD).filter { it.text(ID_FIELD) !in changes.deleted }
        return group.withCategories(left.map { category(it, income) })
    }

    /** [groups] with each queued move's category in its new group, one still waiting to be created included. */
    fun placed(groups: List<JsonObject>): List<JsonObject> {
        val all = groups + newGroups()
        val ids = all.mapNotNull { it.text(ID_FIELD) }.toSet()
        val moved = groups.flatMap { it.objects(CATEGORIES_FIELD) }.filter { structure.moves[it.text(ID_FIELD)] in ids }
        if (moved.isEmpty()) return groups
        return all.map { group ->
            val arriving = moved.filter { structure.moves[it.text(ID_FIELD)] == group.text(ID_FIELD) }
            val staying = group.objects(CATEGORIES_FIELD) - moved.toSet()
            group.withCategories(staying + arriving)
        }
    }

    /** [groups] with the hides and shows still waiting to sync marked on their groups and categories. */
    fun hiding(groups: List<JsonObject>): List<JsonObject> {
        if (structure.hidden.isEmpty()) return groups
        return groups.map { group ->
            val marked = group.marked()
            marked.withCategories(marked.objects(CATEGORIES_FIELD).map { it.marked() })
        }
    }

    private fun JsonObject.marked(): JsonObject {
        val hidden = text(ID_FIELD)?.let(structure.hidden::get) ?: return this
        return JsonObject(this + (HIDDEN_FIELD to JsonPrimitive(hidden)))
    }

    fun newGroups(): List<JsonObject> {
        val synced = syncedGroups.mapNotNull { it.text(ID_FIELD) }.toSet()
        return (structure.groups - synced).map { (id, create) ->
            JsonObject(
                mapOf(
                    ID_FIELD to JsonPrimitive(id),
                    NAME_FIELD to JsonPrimitive(create.name),
                    IS_INCOME_COLUMN to JsonPrimitive(create.income),
                ),
            )
        }
    }

    /**
     * How a tracking sheet's totals change, which count the shown categories of shown expense groups: [groups] and the
     * categories waiting to be created in one against the synced month.
     */
    fun trackingChange(groups: List<JsonObject>): TotalsChange {
        val after = groups.shownExpenses() + newCategories(groups + newGroups())
        val before = syncedGroups.shownExpenses()
        return TotalsChange(
            after.sumOf { it.assignedMinor() } - before.sumOf { it.assignedMinor() },
            after.sumOf { it.activityMinor() } - before.sumOf { it.activityMinor() },
            after.sumOf { it.balanceMinor() } - before.sumOf { it.balanceMinor() },
        )
    }

    fun newCategories(groups: List<JsonObject>): List<JsonObject> {
        val shown = groups.filter { it.isShownExpense() }.mapNotNull { it.text(ID_FIELD) }.toSet()
        return structure.categories
            .filter { (id, groupId) -> id !in syncedIds && id !in changes.deleted && (structure.moves[id] ?: groupId) in shown }
            .map { (id, _) -> category(JsonObject(mapOf(ID_FIELD to JsonPrimitive(id))), income = false) }
    }

    fun category(
        category: JsonObject,
        income: Boolean,
    ): JsonObject {
        val id = category.text(ID_FIELD) ?: return category
        val carryover = changes.edits.carryovers[id] ?: category.flag(CARRYOVER_FIELD)
        val figures = category.withIncoming(changes.incoming[id])
        if (income && envelope) {
            return JsonObject(
                category +
                    listOfNotNull(
                        RECEIVED_FIELD to JsonPrimitive(figures.activityMinor),
                        carryover?.let {
                            CARRYOVER_FIELD to
                                JsonPrimitive(it)
                        },
                    ),
            )
        }
        val assigned = changes.edits.merged[id] ?: figures.assignedMinor
        if (!income && (envelope || !category.isHiddenCategory())) assignedDelta += assigned - figures.assignedMinor
        return JsonObject(
            category +
                listOfNotNull(
                    category.field(BUDGETED_FIELD, ASSIGNED_FIELD) to JsonPrimitive(assigned),
                    category.field(ACTIVITY_FIELD, SPENT_FIELD, RECEIVED_FIELD) to JsonPrimitive(figures.activityMinor),
                    BALANCE_FIELD to JsonPrimitive(figures.balanceMinor + (assigned - figures.assignedMinor)),
                    carryover?.let { CARRYOVER_FIELD to JsonPrimitive(it) },
                ),
        )
    }
}

private fun List<JsonObject>.categoryIds(): Set<String> = flatMap { it.objects(CATEGORIES_FIELD) }.mapNotNull { it.text(ID_FIELD) }.toSet()

private fun List<JsonObject>.shownExpenses(): List<JsonObject> =
    filter { it.isShownExpense() }.flatMap { it.objects(CATEGORIES_FIELD) }.filterNot { it.isHiddenCategory() }

private fun JsonObject.isShownExpense(): Boolean = isIncomeGroup() != true && flag(HIDDEN_FIELD) != true

private fun JsonObject.withCategories(categories: List<JsonObject>) = JsonObject(this + (CATEGORIES_FIELD to JsonArray(categories)))

/** The field [this] keeps a figure in: [preferred] unless only one of [others] is there. */
private fun JsonObject.field(
    preferred: String,
    vararg others: String,
): String = if (preferred in this) preferred else others.firstOrNull { it in this } ?: preferred
