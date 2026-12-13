package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import kotlinx.serialization.json.Json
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
        pendingBudgetMutations,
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
) {
    val categoryNames = categoryRecords.associate { it.recordId to (it.recordName() ?: it.recordId) }
    val groupNames = categoryGroupRecords.associate { it.recordId to (it.recordName() ?: it.recordId) }
    val effectiveBudgetOverrides = categoryBudgetOverrides.toMutableMap()
    val effectiveCarryoverOverrides = categoryCarryoverOverrides.toMutableMap()
    val pendingCategoryIds = (categoryBudgetOverrides.keys + categoryCarryoverOverrides.keys).toMutableSet()
    var heldForNextMonthOverride: Long? = null
    var heldForNextMonthPending = false
    var assignedDelta = 0L

    fun build(): LiveBudgetMonthSummary {
        val monthId = month.stringValue("month") ?: monthRecord.recordId
        val matchingPlanMutations = pendingBudgetMutations.filter { it.isForBudgetMonth(monthId) }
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
        return LiveBudgetMonthSummary(
            toBudgetMinor =
                month.longValue("toBudget")?.minus(assignedDelta)?.plus(
                    heldForNextMonthOverride?.let { (month.longValue("forNextMonth") ?: 0L) - it } ?: 0L,
                ),
            incomeAvailableMinor = month.longValue("incomeAvailable"),
            totalBudgetedMinor =
                month.longValue("totalBudgeted")?.let {
                    if (month.longValue("toBudget") != null) it - assignedDelta else it + assignedDelta
                },
            totalSpentMinor = month.longValue("totalSpent"),
            groups = groupsWithPendingCategories,
            heldForNextMonthMinor = heldForNextMonthOverride ?: month.longValue("forNextMonth"),
            heldForNextMonthPending = heldForNextMonthPending,
            totalIncomeMinor = month.longValue("totalIncome"),
            lastMonthOverspentMinor = month.longValue("lastMonthOverspent"),
            totalBalanceMinor = month.longValue("totalBalance")?.plus(assignedDelta),
        )
    }

    fun originalAssignments(): Map<String, Long> =
        (month["categoryGroups"] as? JsonArray)
            ?.flatMap { element ->
                val group = element as? JsonObject ?: return@flatMap emptyList()
                (group["categories"] as? JsonArray)
                    ?.mapNotNull { categoryElement ->
                        val category = categoryElement as? JsonObject ?: return@mapNotNull null
                        val id = category.stringValue("id") ?: return@mapNotNull null
                        id to (category.longValue("budgeted") ?: category.longValue("assigned") ?: 0L)
                    }.orEmpty()
            }.orEmpty()
            .toMap()

    fun replayPlanMutations(
        matchingPlanMutations: List<QueuedBudgetReorder>,
        originalAssignments: Map<String, Long>,
    ) {
        val replayedAssignments = originalAssignments.toMutableMap()
        var replayedHold = month.longValue("forNextMonth")
        matchingPlanMutations.forEach { move ->
            val payload = move.payloadJson?.let(::parseQueuedBudgetPayload) ?: return@forEach
            when (move.kind) {
                BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH -> {
                    replayedHold = (replayedHold ?: 0L) + (payload.longValue("amountMinor") ?: 0L)
                    heldForNextMonthPending = true
                }

                BudgetReorderKind.RESET_BUDGET_HOLD -> {
                    replayedHold = 0L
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
                payload.longValue("amountMinor")?.let { amount ->
                    replayedAssignments[move.itemId] = amount
                    effectiveBudgetOverrides[move.itemId] = amount
                    pendingCategoryIds += move.itemId
                }
            }

            BudgetReorderKind.APPLY_BUDGET_TEMPLATE, BudgetReorderKind.APPLY_GOAL_TEMPLATES -> {
                payload.assignmentEntries().forEach { (categoryId, amountMinor) ->
                    replayedAssignments[categoryId] = amountMinor
                    effectiveBudgetOverrides[categoryId] = amountMinor
                    pendingCategoryIds += categoryId
                }
            }

            BudgetReorderKind.MOVE_BUDGET_MONEY -> {
                replayMoneyMove(payload, replayedAssignments)
            }

            BudgetReorderKind.SET_CATEGORY_CARRYOVER -> {
                payload.booleanValue("enabled")?.let { enabled ->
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
        val fromCategoryId = payload.stringValue("fromCategoryId") ?: return
        val toCategoryId = payload.stringValue("toCategoryId") ?: return
        val amount = payload.longValue("amountMinor") ?: return
        replayedAssignments[fromCategoryId] = (replayedAssignments[fromCategoryId] ?: 0L) - amount
        replayedAssignments[toCategoryId] = (replayedAssignments[toCategoryId] ?: 0L) + amount
        effectiveBudgetOverrides[fromCategoryId] = replayedAssignments.getValue(fromCategoryId)
        effectiveBudgetOverrides[toCategoryId] = replayedAssignments.getValue(toCategoryId)
        pendingCategoryIds += fromCategoryId
        pendingCategoryIds += toCategoryId
    }

    fun monthGroups(): List<LiveCategoryGroupSummary> =
        (month["categoryGroups"] as? JsonArray)
            ?.mapNotNull { element ->
                val group = element as? JsonObject ?: return@mapNotNull null
                if (categoryGroupVisibilityOverrides[group.stringValue("id").orEmpty()] ?: group.booleanValue("hidden") == true) {
                    return@mapNotNull null
                }
                val groupId = group.stringValue("id") ?: return@mapNotNull null
                val categories =
                    (group["categories"] as? JsonArray)
                        ?.mapNotNull { categoryElement -> monthCategory(group, groupId, categoryElement) }
                        .orEmpty()
                LiveCategoryGroupSummary(
                    id = groupId,
                    name = categoryGroupNameOverrides[groupId] ?: groupNames[groupId] ?: group.stringValue("name") ?: groupId,
                    categories = categories,
                    isIncome =
                        group.isIncomeGroup()
                            ?: categoryGroupRecords
                                .firstOrNull { it.recordId == groupId }
                                ?.recordBody()
                                ?.booleanValue("is_income")
                            ?: false,
                )
            }.orEmpty()

    fun monthCategory(
        group: JsonObject,
        groupId: String,
        categoryElement: JsonElement,
    ): LiveCategorySummary? {
        val category = categoryElement as? JsonObject ?: return null
        val categoryId = category.stringValue("id") ?: return null
        if (categoryId in deletedCategoryIds) return null
        if (categoryGroupIdOverrides[categoryId]?.let { it != groupId } == true) return null
        if (category.isHiddenCategory(categoryVisibilityOverrides[categoryId])) return null
        val originalAssigned = category.assignedMinor()
        val assigned = effectiveBudgetOverrides[categoryId] ?: originalAssigned
        if (group.isIncomeGroup() != true) assignedDelta += assigned - originalAssigned
        val activity = category.activityMinor()
        val originalBalance = category.longValue("balance") ?: (originalAssigned + activity)
        return LiveCategorySummary(
            id = categoryId,
            name =
                categoryNameOverrides[categoryId] ?: categoryNames[categoryId] ?: category.stringValue("name")
                    ?: categoryId,
            assignedMinor = assigned,
            activityMinor = activity,
            balanceMinor = originalBalance + (assigned - originalAssigned),
            carryover = category.carryover(effectiveCarryoverOverrides[categoryId]),
            pendingChanges = categoryId in pendingCategoryIds,
        )
    }

    fun addRecordOnlyCategories(completeGroups: MutableList<LiveCategoryGroupSummary>) {
        categoryRecords.forEach { record ->
            if (record.recordId in deletedCategoryIds) return@forEach
            val categoryBody = record.recordBody() ?: return@forEach
            if (categoryBody.isHiddenCategory(categoryVisibilityOverrides[record.recordId])) return@forEach
            val groupId =
                categoryGroupIdOverrides[record.recordId]
                    ?: categoryBody.stringValue("group")
                    ?: categoryBody.stringValue("group_id")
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
        val groupRecord = categoryGroupRecords.firstOrNull { it.recordId == groupId } ?: return null
        val groupBody = groupRecord.recordBody()
        if (categoryGroupVisibilityOverrides[groupId] == true ||
            groupBody?.booleanValue("hidden") == true ||
            groupBody?.booleanValue("deleted") == true
        ) {
            return null
        }
        completeGroups +=
            LiveCategoryGroupSummary(
                id = groupId,
                name = categoryGroupNameOverrides[groupId] ?: groupNames[groupId] ?: groupId,
                categories = emptyList(),
                isIncome = groupBody?.booleanValue("is_income") ?: groupBody?.booleanValue("isIncome") ?: false,
            )
        return completeGroups.lastIndex
    }

    fun applyCategoryGroupMoves(groupsWithPendingCategories: MutableList<LiveCategoryGroupSummary>) {
        categoryGroupIdOverrides.forEach { (categoryId, targetGroupId) ->
            if (categoryId in deletedCategoryIds || categoryVisibilityOverrides[categoryId] == true) return@forEach
            val categoryRecord = categoryRecords.firstOrNull { it.recordId == categoryId } ?: return@forEach
            val name = categoryNameOverrides[categoryId] ?: categoryRecord.recordName() ?: categoryId
            val targetIndex = groupsWithPendingCategories.indexOfFirst { it.id == targetGroupId }
            if (targetIndex < 0) return@forEach
            val movedCategory = groupsWithPendingCategories.flatMap { it.categories }.firstOrNull { it.id == categoryId }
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
    val assigned = movedCategory?.assignedMinor ?: body?.longValue("budgeted") ?: body?.longValue("assigned") ?: 0
    val activity = movedCategory?.activityMinor ?: body?.longValue("activity") ?: body?.longValue("spent") ?: 0
    return LiveCategorySummary(
        id = categoryId,
        name = name,
        assignedMinor = assigned,
        activityMinor = activity,
        balanceMinor = movedCategory?.balanceMinor ?: assigned + activity,
        carryover = movedCategory?.carryover ?: body?.booleanValue("carryover") ?: false,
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

private fun JsonObject.isHiddenCategory(visibilityOverride: Boolean?): Boolean =
    (visibilityOverride ?: booleanValue("hidden") ?: false) || booleanValue("deleted") == true

private fun JsonObject.carryover(override: Boolean?): Boolean = override ?: booleanValue("carryover") ?: false

private fun JsonObject.assignedMinor(): Long = longValue("budgeted") ?: longValue("assigned") ?: 0L

private fun JsonObject.activityMinor(): Long = longValue("activity") ?: longValue("spent") ?: longValue("received") ?: 0L

private fun JsonObject.isIncomeGroup(): Boolean? = booleanValue("is_income") ?: booleanValue("isIncome")

private fun parseQueuedBudgetPayload(payload: String): JsonObject? =
    runCatching { Json.parseToJsonElement(payload) as? JsonObject }.getOrNull()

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
    return payloadJson?.let(::parseQueuedBudgetPayload)?.stringValue("month") == monthId
}

private fun JsonObject.assignmentEntries(): List<Pair<String, Long>> =
    (this["assignments"] as? JsonArray)
        ?.mapNotNull { element ->
            val assignment = element as? JsonObject ?: return@mapNotNull null
            val categoryId = assignment.stringValue("categoryId") ?: return@mapNotNull null
            val amountMinor = assignment.longValue("amountMinor") ?: return@mapNotNull null
            categoryId to amountMinor
        }.orEmpty()
