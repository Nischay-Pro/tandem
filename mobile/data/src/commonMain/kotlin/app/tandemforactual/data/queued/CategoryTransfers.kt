package app.tandemforactual.data.queued

import kotlinx.serialization.json.JsonObject

/**
 * Each category's group once queued moves sync, the income groups, and the income categories, which decide whether a
 * delete moves a budget: a category's own flag, else its group's for one the month doesn't list.
 */
class CategoryHomes(
    val groupOf: MutableMap<String, String>,
    val incomeGroupIds: Set<String>,
    val incomeCategoryIds: Set<String>,
)

/**
 * Where each category of [month] sits: [pendingCategories], categories still waiting to be created, by group, and
 * [groupIds] the groups queued moves put categories in.
 */
fun categoryHomes(
    month: JsonObject,
    pendingCategories: Map<String, String>,
    groupIds: Map<String, String>,
): CategoryHomes {
    val groups = month.objects(CATEGORY_GROUPS_FIELD)
    val synced =
        groups.flatMap { group ->
            group.objects(CATEGORIES_FIELD).mapNotNull { category -> category.text(ID_FIELD)?.let { it to group.text(ID_FIELD).orEmpty() } }
        }
    val incomeGroupIds = groups.filter { it.isIncomeGroup() == true }.mapNotNull { it.text(ID_FIELD) }.toSet()
    val ownFlags =
        groups
            .flatMap { it.objects(CATEGORIES_FIELD) }
            .mapNotNull { category ->
                category.text(ID_FIELD)?.let { id -> category.flag(IS_INCOME_COLUMN)?.let { id to it } }
            }.toMap()
    val groupOf = (pendingCategories + synced).mapValuesTo(mutableMapOf()) { (id, groupId) -> groupIds[id] ?: groupId }
    return CategoryHomes(
        groupOf = groupOf,
        incomeGroupIds = incomeGroupIds,
        incomeCategoryIds = groupOf.filter { (id, groupId) -> ownFlags[id] ?: (groupId in incomeGroupIds) }.keys,
    )
}

/**
 * Replays a queued delete on [this], the budgets that transfers moved, and returns the categories it deletes. Like
 * Actual's deleteCategory, which checks the category's own is_income, a deleted expense category's budget is added to
 * its transfer category's and an income category's goes nowhere, while a deleted group moves every category's budget.
 */
internal fun MutableMap<String, Long>.transferDeletedBudget(
    delete: QueuedBudgetEdit,
    assignments: Map<String, Long>,
    homes: CategoryHomes,
): Set<String> {
    val deleted =
        if (delete.kind ==
            QueuedEditKind.DELETE_CATEGORY_GROUP
        ) {
            homes.groupOf.filterValues { it == delete.itemId }.keys
        } else {
            setOf(delete.itemId)
        }
    val moved = deleted.filter { delete.kind == QueuedEditKind.DELETE_CATEGORY_GROUP || it !in homes.incomeCategoryIds }
    val amount = moved.sumOf { this[it] ?: assignments[it] ?: 0L }
    if (delete.kind == QueuedEditKind.DELETE_CATEGORY) homes.groupOf -= delete.itemId
    delete.targetId?.let { this[it] = (this[it] ?: assignments[it] ?: 0L) + amount }
    return deleted
}

/**
 * Where each category's transactions go once the queued deletes sync, as Actual's category mapping sends them: a delete
 * with a transfer category sends the category there, along with every category already sent to it, and a group delete
 * does so for each category the group has held. [groupOf] is each category's group.
 */
fun pendingCategoryTransfers(
    edits: List<QueuedBudgetEdit>,
    groupOf: Map<String, String>,
): Map<String, String> {
    val targets = mutableMapOf<String, String>()
    edits.withoutUndoneDeletes().forEach { edit ->
        val transferId = edit.targetId ?: return@forEach
        val sources =
            when (edit.kind) {
                QueuedEditKind.DELETE_CATEGORY -> setOf(edit.itemId)
                QueuedEditKind.DELETE_CATEGORY_GROUP -> groupOf.filterValues { it == edit.itemId }.keys
                else -> emptySet()
            }
        sources.filter { it != transferId }.forEach { source ->
            targets.entries.filter { it.value == source }.forEach { it.setValue(transferId) }
            targets[source] = transferId
        }
    }
    return targets
}

/**
 * What a category takes in for the month from the categories deleted into it and from earlier months' edits carried in,
 * in the synced month's figures.
 */
class TransferredFigures(
    val assignedMinor: Long,
    val activityMinor: Long,
    val balanceMinor: Long,
)

/** [this] synced month category's figures with [incoming] added, what deleted categories and earlier months' edits bring it. */
fun JsonObject.withIncoming(incoming: TransferredFigures?): TransferredFigures =
    TransferredFigures(
        assignedMinor() + (incoming?.assignedMinor ?: 0L),
        activityMinor() + (incoming?.activityMinor ?: 0L),
        balanceMinor() + (incoming?.balanceMinor ?: 0L),
    )

/** How much a month's budgeted, spent and balance totals change once the queued edits sync. */
class TotalsChange(
    val budgetedMinor: Long,
    val spentMinor: Long,
    val balanceMinor: Long,
)
