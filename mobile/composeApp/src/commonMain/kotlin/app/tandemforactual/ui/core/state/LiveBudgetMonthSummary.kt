package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.ACTIVITY_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ASSIGNED_FIELD
import app.tandemforactual.ui.core.ASSIGNMENTS_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CARRYOVER_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.DELETED_FIELD
import app.tandemforactual.ui.core.ENABLED_FIELD
import app.tandemforactual.ui.core.FOR_NEXT_MONTH_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.IS_INCOME_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.SPENT_FIELD
import app.tandemforactual.ui.core.TOTAL_BALANCE_FIELD
import app.tandemforactual.ui.core.TOTAL_BUDGETED_FIELD
import app.tandemforactual.ui.core.TOTAL_SPENT_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.session.undoneMove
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
    ).build()
}

/** Builds one month's budget summary, replaying changes still waiting on the device over the synced month. */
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
) {
    val categoryNames = categoryRecords.associate { it.recordId to (it.recordName() ?: it.recordId) }
    val shownNames = categoryNames + categoryNameOverrides
    val groupNames = categoryGroupRecords.associate { it.recordId to (it.recordName() ?: it.recordId) }
    val effectiveBudgetOverrides = categoryBudgetOverrides.toMutableMap()
    val effectiveCarryoverOverrides = categoryCarryoverOverrides.toMutableMap()
    val pendingCategoryIds = (categoryBudgetOverrides.keys + categoryCarryoverOverrides.keys).toMutableSet()
    val transferredBudgets = mutableMapOf<String, Long>()
    var heldForNextMonthOverride: Long? = null
    var heldForNextMonthPending = false
    var assignedDelta = 0L
    var replayBaseAssignedTotal = 0L
    val monthId = month.stringValue(MONTH_FIELD) ?: monthRecord.recordId
    val envelope = month.longValue(TO_BUDGET_FIELD) != null
    val movedCategories = mutableMapOf<String, LiveCategorySummary>()
    val deletedGroupIds =
        pendingBudgetMutations.filter { it.kind == BudgetReorderKind.DELETE_CATEGORY_GROUP }.mapTo(mutableSetOf()) { it.itemId }
    val transfers =
        pendingCategoryTransfers(pendingBudgetMutations, categoryHomes(month, pendingCategories, categoryGroupIdOverrides).groupOf)
    val transferred =
        transfers.takeIf { it.isNotEmpty() }?.let {
            val months = monthsThrough(monthHistory, monthId, month)
            val edits = monthEdits(months.dropLast(1), pendingBudgetMutations, pendingCategories, categoryGroupIdOverrides, it.keys)
            transferredMonth(months.map { (_, body) -> body }, it, envelope, edits)
        } ?: noTransfers

    fun build(): LiveBudgetMonthSummary {
        val matchingPlanMutations =
            pendingBudgetMutations.filter { it.isForBudgetMonth(monthId) || it.kind in budgetDeleteKinds }
        val originalAssignments = originalAssignments()
        if (matchingPlanMutations.isNotEmpty()) replayPlanMutations(matchingPlanMutations, originalAssignments)
        val groups = monthGroups()
        val completeGroups = groups.toMutableList()
        addRecordOnlyCategories(completeGroups)
        val groupsWithPendingCreates =
            completeGroups + pendingCategoryGroups.filterNot { pending -> completeGroups.any { it.id == pending.id } }
        val groupsWithPendingCategories = groupsWithPendingCreates.toMutableList()
        applyCategoryGroupMoves(groupsWithPendingCategories)
        addPendingCategories(groupsWithPendingCategories)
        val totals =
            if (envelope) {
                TotalsChange(-assignedDelta, 0L, assignedDelta + transferred.totalBalanceMinor)
            } else {
                trackingTotalsChange(month, groupsWithPendingCategories, categoryGroupRecords)
            }
        val heldChange = heldForNextMonthOverride?.let { (month.longValue(FOR_NEXT_MONTH_FIELD) ?: 0L) - it } ?: 0L
        return LiveBudgetMonthSummary(
            toBudgetMinor = month.longValue(TO_BUDGET_FIELD)?.minus(assignedDelta)?.plus(heldChange + transferred.toBudgetMinor),
            incomeAvailableMinor = month.longValue("incomeAvailable")?.plus(transferred.incomeAvailableMinor),
            totalBudgetedMinor = month.longValue(TOTAL_BUDGETED_FIELD)?.plus(totals.budgetedMinor),
            totalSpentMinor = month.longValue(TOTAL_SPENT_FIELD)?.plus(totals.spentMinor),
            groups = groupsWithPendingCategories,
            heldForNextMonthMinor = heldForNextMonthOverride ?: month.longValue(FOR_NEXT_MONTH_FIELD),
            heldForNextMonthPending = heldForNextMonthPending,
            totalIncomeMinor = month.longValue("totalIncome"),
            lastMonthOverspentMinor = month.longValue("lastMonthOverspent")?.plus(transferred.lastMonthOverspentMinor),
            totalBalanceMinor = month.longValue(TOTAL_BALANCE_FIELD)?.plus(totals.balanceMinor),
            totalBudgetIncomeMinor =
                budgetIncomeMinor(
                    month,
                    PendingIncomeEdits(
                        budgets = effectiveBudgetOverrides + transferredBudgets,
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

    fun originalAssignments(): Map<String, Long> =
        (month[CATEGORY_GROUPS_FIELD] as? JsonArray)
            ?.flatMap { element ->
                val group = element as? JsonObject ?: return@flatMap emptyList()
                (group[CATEGORIES_FIELD] as? JsonArray)
                    ?.mapNotNull { categoryElement ->
                        val category = categoryElement as? JsonObject ?: return@mapNotNull null
                        val id = category.stringValue(ID_FIELD) ?: return@mapNotNull null
                        id to (category.longValue(BUDGETED_FIELD) ?: category.longValue(ASSIGNED_FIELD) ?: 0L)
                    }.orEmpty()
            }.orEmpty()
            .toMap()

    fun replayPlanMutations(
        matchingPlanMutations: List<QueuedBudgetReorder>,
        originalAssignments: Map<String, Long>,
    ) {
        val replayedAssignments = originalAssignments.toMutableMap()
        replayBaseAssignedTotal = originalAssignments.values.sum()
        var replayedHold = month.longValue(FOR_NEXT_MONTH_FIELD)
        val homes = categoryHomes(month, pendingCategories, categoryGroupIdOverrides)
        matchingPlanMutations.forEach { move ->
            if (move.kind in budgetDeleteKinds) {
                transferredBudgets.transferDeletedBudget(move, replayedAssignments, homes)
                return@forEach
            }
            val payload = parseQueuePayload(move.payloadJson) ?: return@forEach
            when (move.kind) {
                BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH -> {
                    val forNextMonth = month.longValue(FOR_NEXT_MONTH_FIELD) ?: 0L
                    val toBudget =
                        (month.longValue(TO_BUDGET_FIELD) ?: 0L) - (replayedAssignments.values.sum() - replayBaseAssignedTotal) +
                            forNextMonth - (replayedHold ?: forNextMonth)
                    replayedHold = heldAfterHold(toBudget, replayedHold ?: 0L, payload.longValue(AMOUNT_MINOR_FIELD) ?: 0L)
                    heldForNextMonthOverride = replayedHold
                    heldForNextMonthPending = true
                }

                BudgetReorderKind.RESET_BUDGET_HOLD -> {
                    replayedHold = 0L
                    heldForNextMonthOverride = replayedHold
                    heldForNextMonthPending = true
                }

                else -> {
                    replayAssignmentMutation(move, payload, replayedAssignments)
                }
            }
        }
        heldForNextMonthOverride = replayedHold
    }

    fun replayAssignmentMutation(
        move: QueuedBudgetReorder,
        payload: JsonObject,
        replayedAssignments: MutableMap<String, Long>,
    ) {
        when (move.kind) {
            BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
                payload.longValue(AMOUNT_MINOR_FIELD)?.let { amount ->
                    replayedAssignments[move.itemId] = amount
                    effectiveBudgetOverrides[move.itemId] = amount
                    transferredBudgets -= move.itemId
                    pendingCategoryIds += move.itemId
                }
            }

            BudgetReorderKind.APPLY_BUDGET_TEMPLATE, BudgetReorderKind.APPLY_GOAL_TEMPLATES -> {
                payload.assignmentEntries().forEach { (categoryId, amountMinor) ->
                    replayedAssignments[categoryId] = amountMinor
                    effectiveBudgetOverrides[categoryId] = amountMinor
                    transferredBudgets -= categoryId
                    pendingCategoryIds += categoryId
                }
            }

            BudgetReorderKind.MOVE_BUDGET_MONEY -> {
                replayMoneyMove(payload, replayedAssignments)
            }

            BudgetReorderKind.SET_CATEGORY_CARRYOVER -> {
                payload.booleanValue(ENABLED_FIELD)?.let { enabled ->
                    effectiveCarryoverOverrides[move.itemId] = enabled
                    pendingCategoryIds += move.itemId
                }
            }

            else -> {}
        }
    }

    fun replayMoneyMove(
        payload: JsonObject,
        replayedAssignments: MutableMap<String, Long>,
    ) {
        val fromCategoryId = payload.stringValue(FROM_CATEGORY_ID_FIELD) ?: return
        val toCategoryId = payload.stringValue(TO_CATEGORY_ID_FIELD) ?: return
        val requested = payload.longValue(AMOUNT_MINOR_FIELD) ?: return
        val undone = payload.undoneMove()
        val forNextMonth = month.longValue(FOR_NEXT_MONTH_FIELD) ?: 0L
        val toBudget =
            (month.longValue(TO_BUDGET_FIELD) ?: 0L) - (replayedAssignments.values.sum() - replayBaseAssignedTotal) +
                forNextMonth - (heldForNextMonthOverride ?: forNextMonth)
        val amount = if (undone == null && fromCategoryId == TO_BUDGET_ID) toBudgetCap(requested, toBudget) else requested
        listOf(Triple(fromCategoryId, undone?.toAssigned, -amount), Triple(toCategoryId, undone?.fromAssigned, amount))
            .filter { it.first != TO_BUDGET_ID }
            .forEach { (categoryId, restored, change) ->
                replayedAssignments[categoryId] = restored ?: ((replayedAssignments[categoryId] ?: 0L) + change)
                effectiveBudgetOverrides[categoryId] = replayedAssignments.getValue(categoryId)
                transferredBudgets[categoryId]?.let { transferredBudgets[categoryId] = restored ?: (it + change) }
                pendingCategoryIds += categoryId
            }
    }

    fun monthGroups(): List<LiveCategoryGroupSummary> =
        (month[CATEGORY_GROUPS_FIELD] as? JsonArray)
            ?.mapNotNull { element ->
                val group = element as? JsonObject ?: return@mapNotNull null
                if (categoryGroupVisibilityOverrides[group.stringValue(ID_FIELD).orEmpty()] ?: group.booleanValue(HIDDEN_FIELD) == true) {
                    return@mapNotNull null
                }
                val groupId = group.stringValue(ID_FIELD)?.takeUnless { it in deletedGroupIds } ?: return@mapNotNull null
                val categories =
                    (group[CATEGORIES_FIELD] as? JsonArray)
                        ?.mapNotNull { categoryElement -> monthCategory(group, groupId, categoryElement) }
                        .orEmpty()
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
        val incoming = transferred.incoming[categoryId]
        val synced = category.withIncoming(incoming)
        val originalAssigned = synced.assignedMinor
        val assigned = transferredBudgets[categoryId] ?: effectiveBudgetOverrides[categoryId] ?: originalAssigned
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
                val assigned = effectiveBudgetOverrides[category.id] ?: category.assignedMinor
                val assignedDeltaForCategory = assigned - category.assignedMinor
                if (!group.isIncome) assignedDelta += assignedDeltaForCategory
                groupsWithPendingCategories[groupIndex] =
                    group.copy(
                        categories =
                            group.categories +
                                category.copy(
                                    assignedMinor = assigned,
                                    balanceMinor = category.balanceMinor + assignedDeltaForCategory,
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

private val pendingBudgetPlanMutationKinds =
    setOf(
        BudgetReorderKind.SET_CATEGORY_AMOUNT,
        BudgetReorderKind.SET_CATEGORY_CARRYOVER,
        BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
        BudgetReorderKind.APPLY_GOAL_TEMPLATES,
        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
        BudgetReorderKind.RESET_BUDGET_HOLD,
        BudgetReorderKind.MOVE_BUDGET_MONEY,
    )

private fun QueuedBudgetReorder.isForBudgetMonth(monthId: String): Boolean {
    if (kind !in pendingBudgetPlanMutationKinds) return false
    return parseQueuePayload(payloadJson)?.stringValue(MONTH_FIELD) == monthId
}

private fun JsonObject.assignmentEntries(): List<Pair<String, Long>> =
    (this[ASSIGNMENTS_FIELD] as? JsonArray)
        ?.mapNotNull { element ->
            val assignment = element as? JsonObject ?: return@mapNotNull null
            val categoryId = assignment.stringValue(CATEGORY_ID_FIELD) ?: return@mapNotNull null
            val amountMinor = assignment.longValue(AMOUNT_MINOR_FIELD) ?: return@mapNotNull null
            categoryId to amountMinor
        }.orEmpty()
