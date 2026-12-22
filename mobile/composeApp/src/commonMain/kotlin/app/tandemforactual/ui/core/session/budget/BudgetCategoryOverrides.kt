package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.counting.PendingCategoryDeletes
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.categoryGroupIdOverridesFor
import app.tandemforactual.ui.core.session.categoryGroupNameOverridesFor
import app.tandemforactual.ui.core.session.categoryGroupVisibilityOverridesFor
import app.tandemforactual.ui.core.session.categoryNameOverridesFor
import app.tandemforactual.ui.core.session.categoryVisibilityOverridesFor
import app.tandemforactual.ui.core.session.deletedCategoryIdsFor
import app.tandemforactual.ui.core.session.pendingCategoryCreatesFor
import app.tandemforactual.ui.core.session.pendingCategoryGroupCreatesFor
import app.tandemforactual.ui.core.session.resolveCategoryGroupId
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.budgetDeleteKinds
import app.tandemforactual.ui.core.state.categoryGroupIds
import app.tandemforactual.ui.core.state.pendingCategoryDeletesFor
import app.tandemforactual.ui.core.state.pendingCategoryTransfers

internal fun BudgetEditQueue.categoryVisibilityOverridesFor(budgetId: String): Map<String, Boolean> =
    budgetReorderQueue.categoryVisibilityOverridesFor(budgetId)

internal fun BudgetEditQueue.categoryGroupNameOverridesFor(budgetId: String): Map<String, String> =
    budgetReorderQueue.categoryGroupNameOverridesFor(budgetId)

internal fun BudgetEditQueue.categoryNameOverridesFor(budgetId: String): Map<String, String> =
    budgetReorderQueue.categoryNameOverridesFor(budgetId)

internal fun BudgetEditQueue.categoryGroupIdOverridesFor(budgetId: String): Map<String, String> =
    budgetReorderQueue.categoryGroupIdOverridesFor(budgetId)

internal fun BudgetEditQueue.categoryGroupVisibilityOverridesFor(budgetId: String): Map<String, Boolean> =
    budgetReorderQueue.categoryGroupVisibilityOverridesFor(budgetId)

internal fun BudgetEditQueue.deletedCategoryIdsFor(budgetId: String): Set<String> = budgetReorderQueue.deletedCategoryIdsFor(budgetId)

/** Where the queued deletes send each of [categoryRecords]' transactions once they sync, by category id. */
internal fun BudgetEditQueue.pendingCategoryTransfersFor(
    budgetId: String,
    categoryRecords: List<BudgetRecordEntity>,
): Map<String, String> {
    val moves = pendingBudgetMutationsFor(budgetId)
    if (moves.none { it.kind in budgetDeleteKinds && it.targetId != null }) return emptyMap()
    val groupOf =
        if (moves.any { it.kind == BudgetReorderKind.DELETE_CATEGORY_GROUP }) {
            categoryGroupIds(categoryRecords, categoryGroupIdOverridesFor(budgetId))
        } else {
            emptyMap()
        }
    return pendingCategoryTransfers(moves, groupOf)
}

/** The queued category and group deletes as counting and reports read them once they sync. */
internal fun BudgetEditQueue.pendingCategoryDeletesFor(
    budgetId: String,
    categoryRecords: List<BudgetRecordEntity>,
    groupRecords: List<BudgetRecordEntity>,
): PendingCategoryDeletes = budgetReorderQueue.pendingCategoryDeletesFor(budgetId, categoryRecords, groupRecords)

internal fun BudgetEditQueue.pendingCategoryGroupCreatesFor(budgetId: String): List<LiveCategoryGroupSummary> =
    budgetReorderQueue.pendingCategoryGroupCreatesFor(budgetId)

internal fun BudgetEditQueue.pendingCategoryCreatesFor(budgetId: String) = budgetReorderQueue.pendingCategoryCreatesFor(budgetId)

internal fun BudgetEditQueue.resolveCategoryGroupId(
    budgetId: String,
    groupId: String,
): String = budgetReorderQueue.resolveCategoryGroupId(budgetId, groupId)
