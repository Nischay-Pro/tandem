package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.PendingCategorySummary

internal fun BudgetReorderQueueState.pendingCategoryGroupCreatesFor(budgetId: String): List<LiveCategoryGroupSummary> =
    moves
        .filter {
            it.budgetId == budgetId &&
                it.kind in setOf(BudgetReorderKind.CREATE_CATEGORY_GROUP, BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE)
        }.mapNotNull { move ->
            move.name?.let { name ->
                LiveCategoryGroupSummary(
                    id = move.itemId,
                    name = name,
                    categories = emptyList(),
                    isIncome = move.isIncome,
                )
            }
        }

internal fun BudgetReorderQueueState.pendingCategoryCreatesFor(budgetId: String): List<PendingCategorySummary> =
    moves
        .filter {
            it.budgetId == budgetId &&
                it.kind in setOf(BudgetReorderKind.CREATE_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_CREATE)
        }.mapNotNull { move ->
            val name = move.name ?: return@mapNotNull null
            val groupId = move.parentGroupId ?: return@mapNotNull null
            PendingCategorySummary(
                groupId = resolveCategoryGroupId(budgetId, groupId),
                category = LiveCategorySummary(move.itemId, name, 0, 0, 0),
            )
        }
