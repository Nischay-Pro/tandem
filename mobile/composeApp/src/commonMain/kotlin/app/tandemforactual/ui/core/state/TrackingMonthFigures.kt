package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** A tracking budget's month: income expected and received, spending budgeted and spent, and what was saved against the plan. */
internal data class TrackingMonthFigures(
    val expectedIncomeMinor: Long,
    val receivedIncomeMinor: Long,
    val budgetedMinor: Long,
    val spentMinor: Long,
    val overspentCategories: Int,
    val overspentMinor: Long,
) {
    val plannedSavingsMinor: Long get() = expectedIncomeMinor - budgetedMinor
    val savedMinor: Long get() = receivedIncomeMinor - spentMinor
    val savedAgainstPlanMinor: Long get() = savedMinor - plannedSavingsMinor
}

/**
 * Actual's tracking summary for [groups], the month's shown groups. Received income, budgeted and spent are the sheet's
 * own `total-income`, `total-budget-income`, `total-budgeted` and `total-spent` from [month] when it has them, which leave
 * out hidden categories and hidden expense groups but always count the income group, so expected income counts even when
 * that group is hidden. Overspending counts the shown expense categories.
 */
internal fun trackingMonthFigures(
    groups: List<LiveCategoryGroupSummary>,
    month: LiveBudgetMonthSummary?,
): TrackingMonthFigures {
    val income = groups.filter { it.isIncome }
    val expenses = groups.filterNot { it.isIncome }.flatMap { it.categories }
    val overspent = expenses.filter { it.balanceMinor < 0 }
    return TrackingMonthFigures(
        expectedIncomeMinor = month?.totalBudgetIncomeMinor ?: income.sumOf { it.assignedMinor },
        receivedIncomeMinor = month?.totalIncomeMinor ?: income.sumOf { it.activityMinor },
        budgetedMinor = month?.totalBudgetedMinor ?: expenses.sumOf { it.assignedMinor },
        spentMinor = -(month?.totalSpentMinor ?: expenses.sumOf { it.activityMinor }),
        overspentCategories = overspent.size,
        overspentMinor = -overspent.sumOf { it.balanceMinor },
    )
}

/** Queued edits that change which categories the income group counts once they sync, and what each is budgeted. */
internal data class PendingIncomeEdits(
    val budgets: Map<String, Long>,
    val visibility: Map<String, Boolean>,
    val deletedCategoryIds: Set<String>,
    val deletedGroupIds: Set<String>,
    val groupIds: Map<String, String>,
    val pendingCategories: List<PendingCategorySummary>,
)

/** The queued deletes whose transfer category takes the deleted categories' budgets. */
internal val budgetDeleteKinds = setOf(BudgetReorderKind.DELETE_CATEGORY, BudgetReorderKind.DELETE_CATEGORY_GROUP)

/**
 * The sheet's `total-budget-income` once [edits] sync: the first income group left, hidden or not, counting its shown
 * categories, with deleted categories gone and categories moved in or out of the group, as Actual's sheet follows them.
 */
internal fun budgetIncomeMinor(
    month: JsonObject,
    edits: PendingIncomeEdits,
): Long? {
    val groups = month.objects(CATEGORY_GROUPS_FIELD)
    val group = groups.firstOrNull { it.isIncomeGroup() == true && it.stringValue(ID_FIELD) !in edits.deletedGroupIds }
    val budgeted = group?.longValue(BUDGETED_FIELD) ?: return null
    val incomeId = group.stringValue(ID_FIELD) ?: return null
    val synced = groups.flatMap { g -> g.objects(CATEGORIES_FIELD).map { g.stringValue(ID_FIELD) to it } }
    val syncedChange =
        synced.sumOf { (groupId, category) ->
            val id = category.stringValue(ID_FIELD) ?: return@sumOf 0L
            val before = if (groupId == incomeId && !category.isHiddenCategory(null)) category.assignedMinor() else 0L
            val counts = edits.countsAsIncome(id, groupId, incomeId, category.isHiddenCategory(edits.visibility[id]))
            (if (counts) edits.budgets[id] ?: category.assignedMinor() else 0L) - before
        }
    val syncedIds = synced.mapNotNull { (_, category) -> category.stringValue(ID_FIELD) }.toSet()
    val created =
        edits.pendingCategories
            .filter { it.category.id !in syncedIds }
            .filter { edits.countsAsIncome(it.category.id, it.groupId, incomeId, edits.visibility[it.category.id] == true) }
            .sumOf { edits.budgets[it.category.id] ?: it.category.assignedMinor }
    return budgeted + syncedChange + created
}

/** Each category's group once queued moves sync, and the income groups, which decide where a delete moves budgets. */
internal class CategoryHomes(
    val groupOf: MutableMap<String, String>,
    val incomeGroupIds: Set<String>,
)

internal fun categoryHomes(
    month: JsonObject,
    pendingCategories: List<PendingCategorySummary>,
    groupIds: Map<String, String>,
): CategoryHomes {
    val groups = month.objects(CATEGORY_GROUPS_FIELD)
    val synced =
        groups.flatMap { group ->
            group.objects(CATEGORIES_FIELD).mapNotNull { category ->
                category.stringValue(ID_FIELD)?.let { it to group.stringValue(ID_FIELD).orEmpty() }
            }
        }
    val homes = (pendingCategories.map { it.category.id to it.groupId } + synced).toMap()
    return CategoryHomes(
        groupOf = homes.mapValuesTo(mutableMapOf()) { (id, groupId) -> groupIds[id] ?: groupId },
        incomeGroupIds = groups.filter { it.isIncomeGroup() == true }.mapNotNull { it.stringValue(ID_FIELD) }.toSet(),
    )
}

/**
 * Replays a queued delete on [this], the budgets that transfers moved. Like Actual, a deleted expense category's budget
 * is added to its transfer category's and an income category's goes nowhere, while a deleted group moves every
 * category's budget, income or not.
 */
internal fun MutableMap<String, Long>.transferDeletedBudget(
    delete: QueuedBudgetReorder,
    assignments: Map<String, Long>,
    homes: CategoryHomes,
) {
    val sources =
        if (delete.kind == BudgetReorderKind.DELETE_CATEGORY_GROUP) {
            homes.groupOf.filterValues { it == delete.itemId }.keys
        } else {
            setOf(delete.itemId).filterNot { homes.groupOf[it] in homes.incomeGroupIds }
        }
    val moved = sources.sumOf { this[it] ?: assignments[it] ?: 0L }
    if (delete.kind == BudgetReorderKind.DELETE_CATEGORY) homes.groupOf -= delete.itemId
    val transferId = delete.targetId ?: return
    this[transferId] = (this[transferId] ?: assignments[transferId] ?: 0L) + moved
}

private fun PendingIncomeEdits.countsAsIncome(
    categoryId: String,
    groupId: String?,
    incomeId: String,
    hidden: Boolean,
): Boolean = !hidden && categoryId !in deletedCategoryIds && (groupIds[categoryId] ?: groupId) == incomeId

internal fun JsonObject.objects(field: String): List<JsonObject> = (this[field] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

/** Whether the open budget is a tracking budget, where categories get a plan instead of money. */
internal val AppState.isTrackingBudget: Boolean
    get() = selectedBudgetId.isNotBlank() && budgetDisplaySettings?.budgetType == TRACKING_BUDGET_TYPE

/** How much a month's budgeted, spent and balance totals change once the queued edits sync. */
internal class TotalsChange(
    val budgetedMinor: Long,
    val spentMinor: Long,
    val balanceMinor: Long,
)

/**
 * How [groups], the month's shown groups once the queued edits sync, change the tracking sheet's `total-budgeted`,
 * `total-spent` and `total-leftover` in [month], which count only the shown categories of shown expense groups.
 * [groupRecords] say which groups are income when [month] doesn't.
 */
internal fun trackingTotalsChange(
    month: JsonObject,
    groups: List<LiveCategoryGroupSummary>,
    groupRecords: List<BudgetRecordEntity>,
): TotalsChange {
    val incomeGroupIds = groupRecords.filter { it.recordBody()?.booleanValue(IS_INCOME_COLUMN) == true }.map { it.recordId }.toSet()
    val synced =
        month
            .objects(CATEGORY_GROUPS_FIELD)
            .filterNot { group ->
                (group.isIncomeGroup() ?: (group.stringValue(ID_FIELD) in incomeGroupIds)) || group.booleanValue(HIDDEN_FIELD) == true
            }.flatMap { it.objects(CATEGORIES_FIELD) }
            .filterNot { it.isHiddenCategory(null) }
    val shown = groups.filterNot { it.isIncome }
    return TotalsChange(
        shown.sumOf { it.assignedMinor } - synced.sumOf { it.assignedMinor() },
        shown.sumOf { it.activityMinor } - synced.sumOf { it.activityMinor() },
        shown.sumOf { it.balanceMinor } - synced.sumOf { it.longValue(BALANCE_FIELD) ?: (it.assignedMinor() + it.activityMinor()) },
    )
}
