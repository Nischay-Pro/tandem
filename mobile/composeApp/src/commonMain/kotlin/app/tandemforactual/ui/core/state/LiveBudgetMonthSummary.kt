package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.queued.WaitingActivity
import app.tandemforactual.data.queued.categoryHomes
import app.tandemforactual.data.queued.monthChanges
import app.tandemforactual.data.queued.noMonthChanges
import app.tandemforactual.data.queued.pendingCategoryTransfers
import app.tandemforactual.data.queued.queuedMonthTotals
import app.tandemforactual.data.queued.walkMonths
import app.tandemforactual.data.queued.withIncoming
import app.tandemforactual.ui.core.ACTIVITY_FIELD
import app.tandemforactual.ui.core.ASSIGNED_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CARRYOVER_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.DELETED_FIELD
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.IS_INCOME_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.SPENT_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.withoutUndoneDeletes
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal data class LiveBudgetMonthSummary(
    val toBudgetMinor: Long?,
    val incomeAvailableMinor: Long?,
    val totalBudgetedMinor: Long?,
    val totalSpentMinor: Long?,
    val groups: List<LiveCategoryGroupSummary>,
    val heldForNextMonthMinor: Long? = null,
    val heldForNextMonthPending: Boolean = false,
    val heldByHandMinor: Long? = null,
    val autoHeldMinor: Long = 0L,
    val totalIncomeMinor: Long? = null,
    val lastMonthOverspentMinor: Long? = null,
    val totalBalanceMinor: Long? = null,
    val totalBudgetIncomeMinor: Long? = null,
    val categoryTransfers: Map<String, String> = emptyMap(),
)

internal fun liveBudgetMonthSummary(
    monthRecord: BudgetRecordEntity?,
    categoryRecords: List<BudgetRecordEntity>,
    categoryGroupRecords: List<BudgetRecordEntity>,
    categoryVisibilityOverrides: Map<String, Boolean> = emptyMap(),
    categoryGroupNameOverrides: Map<String, String> = emptyMap(),
    categoryNameOverrides: Map<String, String> = emptyMap(),
    categoryGroupIdOverrides: Map<String, String> = emptyMap(),
    categoryGroupVisibilityOverrides: Map<String, Boolean> = emptyMap(),
    deletedCategoryIds: Set<String> = emptySet(),
    pendingCategoryGroups: List<LiveCategoryGroupSummary> = emptyList(),
    pendingCategories: List<PendingCategorySummary> = emptyList(),
    categoryBudgetOverrides: Map<String, Long> = emptyMap(),
    categoryCarryoverOverrides: Map<String, Boolean> = emptyMap(),
    pendingBudgetMutations: List<QueuedBudgetReorder> = emptyList(),
    monthHistory: List<BudgetRecordEntity> = emptyList(),
    activity: WaitingActivity = WaitingActivity(),
): LiveBudgetMonthSummary? {
    monthRecord ?: return null
    val month = monthRecord.recordBody() ?: return null
    return LiveBudgetMonthBuilder(
        monthRecord,
        month,
        categoryRecords,
        categoryGroupRecords,
        categoryVisibilityOverrides,
        categoryGroupNameOverrides,
        categoryNameOverrides,
        categoryGroupIdOverrides,
        categoryGroupVisibilityOverrides,
        deletedCategoryIds,
        pendingCategoryGroups,
        pendingCategories,
        categoryBudgetOverrides,
        categoryCarryoverOverrides,
        pendingBudgetMutations.withoutUndoneDeletes(),
        monthHistory,
        activity,
    ).build()
}

/**
 * Builds one month's budget summary, replaying changes still waiting on the device over the synced month: budget edits,
 * and the [waitingActivity] waiting transaction changes add, which reaches this month through earlier months' rollover too.
 */
private class LiveBudgetMonthBuilder(
    val monthRecord: BudgetRecordEntity,
    val month: JsonObject,
    val categoryRecords: List<BudgetRecordEntity>,
    val categoryGroupRecords: List<BudgetRecordEntity>,
    val categoryVisibilityOverrides: Map<String, Boolean>,
    val categoryGroupNameOverrides: Map<String, String>,
    val categoryNameOverrides: Map<String, String>,
    val categoryGroupIdOverrides: Map<String, String>,
    val categoryGroupVisibilityOverrides: Map<String, Boolean>,
    val deletedCategoryIds: Set<String>,
    val pendingCategoryGroups: List<LiveCategoryGroupSummary>,
    val pendingCategories: List<PendingCategorySummary>,
    val categoryBudgetOverrides: Map<String, Long>,
    val categoryCarryoverOverrides: Map<String, Boolean>,
    val pendingBudgetMutations: List<QueuedBudgetReorder>,
    val monthHistory: List<BudgetRecordEntity>,
    val waitingActivity: WaitingActivity,
) {
    val categoryNames = categoryRecords.associate { it.recordId to (it.recordName() ?: it.recordId) }
    val shownNames = categoryNames + categoryNameOverrides
    val groupNames = categoryGroupRecords.associate { it.recordId to (it.recordName() ?: it.recordId) }
    var assignedDelta = 0L
    val monthId = month.stringValue(MONTH_FIELD) ?: monthRecord.recordId
    val envelope = month.longValue(TO_BUDGET_FIELD) != null
    val movedCategories = mutableMapOf<String, LiveCategorySummary>()
    val deletedGroupIds =
        pendingBudgetMutations.filter { it.kind == BudgetReorderKind.DELETE_CATEGORY_GROUP }.mapTo(mutableSetOf()) { it.itemId }
    val queued = pendingBudgetMutations.queuedEdits()
    val pendingHomes = pendingCategories.associate { it.category.id to it.groupId }
    val transfers =
        pendingCategoryTransfers(queued, categoryHomes(month, pendingHomes, categoryGroupIdOverrides).groupOf)
    val changes =
        if (queued.isEmpty() && !waitingActivity.reaches(monthId)) {
            noMonthChanges
        } else {
            val walked = walkMonths(monthHistory, monthId, month, queued, waitingActivity)
            monthChanges(walked, queued, pendingHomes, categoryGroupIdOverrides, envelope, waitingActivity)
        }
    val effectiveBudgetOverrides = categoryBudgetOverrides + changes.edits.merged
    val effectiveCarryoverOverrides = categoryCarryoverOverrides + changes.edits.carryovers
    val pendingCategoryIds = effectiveBudgetOverrides.keys + effectiveCarryoverOverrides.keys

    fun build(): LiveBudgetMonthSummary {
        val groups = monthGroups()
        val completeGroups = groups.toMutableList()
        addRecordOnlyCategories(completeGroups)
        val groupsWithPendingCreates =
            completeGroups + pendingCategoryGroups.filterNot { pending -> completeGroups.any { it.id == pending.id } }
        val groupsWithPendingCategories = groupsWithPendingCreates.toMutableList()
        applyCategoryGroupMoves(groupsWithPendingCategories)
        addPendingCategories(groupsWithPendingCategories)
        val tracking = if (envelope) null else trackingTotalsChange(month, groupsWithPendingCategories, categoryGroupRecords)
        val totals = queuedMonthTotals(month, changes, assignedDelta, tracking)
        return LiveBudgetMonthSummary(
            toBudgetMinor = totals.toBudgetMinor,
            incomeAvailableMinor = totals.incomeAvailableMinor,
            totalBudgetedMinor = totals.totalBudgetedMinor,
            totalSpentMinor = totals.totalSpentMinor,
            groups = groupsWithPendingCategories,
            heldForNextMonthMinor = totals.heldMinor,
            heldForNextMonthPending = totals.heldPending,
            heldByHandMinor = totals.heldByHandMinor,
            autoHeldMinor = totals.autoHeldMinor,
            totalIncomeMinor = totals.totalIncomeMinor,
            lastMonthOverspentMinor = totals.lastMonthOverspentMinor,
            totalBalanceMinor = totals.totalBalanceMinor,
            totalBudgetIncomeMinor =
                budgetIncomeMinor(
                    month,
                    PendingIncomeEdits(
                        budgets = effectiveBudgetOverrides,
                        visibility = categoryVisibilityOverrides,
                        deletedCategoryIds = deletedCategoryIds,
                        deletedGroupIds = deletedGroupIds,
                        groupIds = categoryGroupIdOverrides,
                        pendingCategories = pendingCategories,
                    ),
                ),
            categoryTransfers = transfers,
        )
    }

    /** The shown groups. A hidden group's categories are still read, as their budgets count and moves can take them out. */
    fun monthGroups(): List<LiveCategoryGroupSummary> =
        (month[CATEGORY_GROUPS_FIELD] as? JsonArray)
            ?.mapNotNull { element ->
                val group = element as? JsonObject ?: return@mapNotNull null
                val groupId = group.stringValue(ID_FIELD)?.takeUnless { it in deletedGroupIds } ?: return@mapNotNull null
                val categories =
                    (group[CATEGORIES_FIELD] as? JsonArray)
                        ?.mapNotNull { categoryElement -> monthCategory(group, groupId, categoryElement) }
                        .orEmpty()
                if (categoryGroupVisibilityOverrides[groupId] ?: group.booleanValue(HIDDEN_FIELD) == true) return@mapNotNull null
                LiveCategoryGroupSummary(
                    id = groupId,
                    name = categoryGroupNameOverrides[groupId] ?: groupNames[groupId] ?: group.stringValue(NAME_FIELD) ?: groupId,
                    categories = categories,
                    isIncome =
                        group.isIncomeGroup()
                            ?: categoryGroupRecords
                                .firstOrNull { it.recordId == groupId }
                                ?.recordBody()
                                ?.booleanValue(IS_INCOME_COLUMN)
                            ?: false,
                )
            }.orEmpty()

    fun monthCategory(
        group: JsonObject,
        groupId: String,
        categoryElement: JsonElement,
    ): LiveCategorySummary? {
        val category = categoryElement as? JsonObject ?: return null
        val categoryId = category.stringValue(ID_FIELD) ?: return null
        if (categoryId in deletedCategoryIds) return null
        val incoming = changes.incoming[categoryId]
        val synced = category.withIncoming(incoming)
        val originalAssigned = synced.assignedMinor
        val assigned = effectiveBudgetOverrides[categoryId] ?: originalAssigned
        val hidden = category.isHiddenCategory(categoryVisibilityOverrides[categoryId])
        if (group.isIncomeGroup() != true && (envelope || !hidden)) assignedDelta += assigned - originalAssigned
        val activity = synced.activityMinor
        val originalBalance = synced.balanceMinor
        val summary =
            LiveCategorySummary(
                id = categoryId,
                name = category.shownName(categoryId, shownNames),
                assignedMinor = assigned,
                activityMinor = activity,
                balanceMinor = originalBalance + (assigned - originalAssigned),
                carryover = category.carryover(effectiveCarryoverOverrides[categoryId]),
                pendingChanges = categoryId in pendingCategoryIds || incoming != null,
            )
        val moved = (categoryGroupIdOverrides[categoryId] ?: groupId) != groupId
        if (moved && !hidden) movedCategories[categoryId] = summary
        return summary.takeUnless { hidden || moved }
    }

    fun addRecordOnlyCategories(completeGroups: MutableList<LiveCategoryGroupSummary>) {
        categoryRecords.forEach { record ->
            if (record.recordId in deletedCategoryIds) return@forEach
            val categoryBody = record.recordBody() ?: return@forEach
            if (categoryBody.isHiddenCategory(categoryVisibilityOverrides[record.recordId])) return@forEach
            val groupId =
                categoryGroupIdOverrides[record.recordId]
                    ?: categoryBody.stringValue(GROUP_FIELD)
                    ?: categoryBody.stringValue(GROUP_ID_COLUMN)
                    ?: return@forEach
            val groupIndex = recordOnlyGroupIndex(completeGroups, groupId) ?: return@forEach
            val group = completeGroups[groupIndex]
            if (group.categories.any { it.id == record.recordId }) return@forEach
            completeGroups[groupIndex] =
                group.copy(
                    categories =
                        group.categories +
                            LiveCategorySummary(
                                id = record.recordId,
                                name = categoryNameOverrides[record.recordId] ?: categoryNames[record.recordId] ?: record.recordId,
                                assignedMinor = 0,
                                activityMinor = 0,
                                balanceMinor = 0,
                            ),
                )
        }
    }

    fun recordOnlyGroupIndex(
        completeGroups: MutableList<LiveCategoryGroupSummary>,
        groupId: String,
    ): Int? {
        val groupIndex = completeGroups.indexOfFirst { it.id == groupId }
        if (groupIndex >= 0) return groupIndex
        if (groupId in deletedGroupIds) return null
        val groupRecord = categoryGroupRecords.firstOrNull { it.recordId == groupId } ?: return null
        val groupBody = groupRecord.recordBody()
        if (categoryGroupVisibilityOverrides[groupId] == true ||
            groupBody?.booleanValue(HIDDEN_FIELD) == true ||
            groupBody?.booleanValue(DELETED_FIELD) == true
        ) {
            return null
        }
        completeGroups +=
            LiveCategoryGroupSummary(
                id = groupId,
                name = categoryGroupNameOverrides[groupId] ?: groupNames[groupId] ?: groupId,
                categories = emptyList(),
                isIncome = groupBody?.booleanValue(IS_INCOME_COLUMN) ?: groupBody?.booleanValue(IS_INCOME_FIELD) ?: false,
            )
        return completeGroups.lastIndex
    }

    fun applyCategoryGroupMoves(groupsWithPendingCategories: MutableList<LiveCategoryGroupSummary>) {
        categoryGroupIdOverrides.forEach { (categoryId, targetGroupId) ->
            if (categoryId in deletedCategoryIds) return@forEach
            val categoryRecord = categoryRecords.firstOrNull { it.recordId == categoryId } ?: return@forEach
            val visibility = categoryVisibilityOverrides[categoryId]
            if (categoryRecord.recordBody()?.isHiddenCategory(visibility) ?: (visibility == true)) return@forEach
            val name = categoryNameOverrides[categoryId] ?: categoryRecord.recordName() ?: categoryId
            val targetIndex = groupsWithPendingCategories.indexOfFirst { it.id == targetGroupId }
            if (targetIndex < 0) return@forEach
            val movedCategory =
                movedCategories[categoryId] ?: groupsWithPendingCategories.flatMap { it.categories }.firstOrNull { it.id == categoryId }
            val moved = movedCategorySummary(categoryId, name, movedCategory, categoryRecord.recordBody(), pendingCategoryIds)
            groupsWithPendingCategories.removeCategory(categoryId)
            val target = groupsWithPendingCategories[targetIndex]
            groupsWithPendingCategories[targetIndex] = target.copy(categories = target.categories + moved)
        }
    }

    fun addPendingCategories(groupsWithPendingCategories: MutableList<LiveCategoryGroupSummary>) {
        pendingCategories.forEach { pending ->
            if (pending.category.id in deletedCategoryIds) return@forEach
            val groupIndex = groupsWithPendingCategories.indexOfFirst { it.id == pending.groupId }
            if (groupIndex < 0) return@forEach
            val group = groupsWithPendingCategories[groupIndex]
            if (group.categories.none { it.id == pending.category.id }) {
                val category = pending.category
                val incoming = changes.incoming[category.id]
                val originalAssigned = category.assignedMinor + (incoming?.assignedMinor ?: 0L)
                val assigned = effectiveBudgetOverrides[category.id] ?: originalAssigned
                val assignedDeltaForCategory = assigned - originalAssigned
                if (!group.isIncome) assignedDelta += assignedDeltaForCategory
                groupsWithPendingCategories[groupIndex] =
                    group.copy(
                        categories =
                            group.categories +
                                category.copy(
                                    assignedMinor = assigned,
                                    activityMinor = category.activityMinor + (incoming?.activityMinor ?: 0L),
                                    balanceMinor = category.balanceMinor + (incoming?.balanceMinor ?: 0L) + assignedDeltaForCategory,
                                    carryover = effectiveCarryoverOverrides[category.id] ?: category.carryover,
                                    pendingChanges = category.pendingChanges || category.id in pendingCategoryIds,
                                ),
                    )
            }
        }
    }
}

private fun movedCategorySummary(
    categoryId: String,
    name: String,
    movedCategory: LiveCategorySummary?,
    body: JsonObject?,
    pendingCategoryIds: Set<String>,
): LiveCategorySummary {
    val assigned = movedCategory?.assignedMinor ?: body?.longValue(BUDGETED_FIELD) ?: body?.longValue(ASSIGNED_FIELD) ?: 0
    val activity = movedCategory?.activityMinor ?: body?.longValue(ACTIVITY_FIELD) ?: body?.longValue(SPENT_FIELD) ?: 0
    return LiveCategorySummary(
        id = categoryId,
        name = name,
        assignedMinor = assigned,
        activityMinor = activity,
        balanceMinor = movedCategory?.balanceMinor ?: assigned + activity,
        carryover = movedCategory?.carryover ?: body?.booleanValue(CARRYOVER_FIELD) ?: false,
        pendingChanges = movedCategory?.pendingChanges ?: categoryId in pendingCategoryIds,
    )
}

private fun MutableList<LiveCategoryGroupSummary>.removeCategory(categoryId: String) {
    indices.forEach { index ->
        val existing = this[index]
        if (existing.categories.any { it.id == categoryId }) {
            this[index] = existing.copy(categories = existing.categories.filterNot { it.id == categoryId })
        }
    }
}

internal fun JsonObject.isHiddenCategory(visibilityOverride: Boolean?): Boolean =
    (visibilityOverride ?: booleanValue(HIDDEN_FIELD) ?: false) || booleanValue(DELETED_FIELD) == true

private fun JsonObject.carryover(override: Boolean?): Boolean = override ?: booleanValue(CARRYOVER_FIELD) ?: false

internal fun JsonObject.assignedMinor(): Long = longValue(BUDGETED_FIELD) ?: longValue(ASSIGNED_FIELD) ?: 0L

internal fun JsonObject.activityMinor(): Long = longValue(ACTIVITY_FIELD) ?: longValue(SPENT_FIELD) ?: longValue("received") ?: 0L

internal fun JsonObject.isIncomeGroup(): Boolean? = booleanValue(IS_INCOME_COLUMN) ?: booleanValue(IS_INCOME_FIELD)

private fun JsonObject.shownName(
    id: String,
    names: Map<String, String>,
): String = names[id] ?: stringValue(NAME_FIELD) ?: id
