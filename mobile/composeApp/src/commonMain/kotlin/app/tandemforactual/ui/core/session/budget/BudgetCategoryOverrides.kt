package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.queued.WaitingEdits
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
import app.tandemforactual.ui.core.state.pendingCategoryTransfers
import app.tandemforactual.ui.core.state.waitingEditsFor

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

/** [budgetId]'s edits waiting to sync, as counting, reports and the budget screen read them. */
internal fun BudgetEditQueue.waitingEditsFor(
    budgetId: String,
    categoryRecords: List<BudgetRecordEntity>,
): WaitingEdits = budgetReorderQueue.copy(moves = countedMutationsFor(budgetId)).waitingEditsFor(budgetId, categoryRecords)

internal fun BudgetEditQueue.pendingCategoryGroupCreatesFor(budgetId: String): List<LiveCategoryGroupSummary> =
    budgetReorderQueue.pendingCategoryGroupCreatesFor(budgetId)

internal fun BudgetEditQueue.pendingCategoryCreatesFor(budgetId: String) = budgetReorderQueue.pendingCategoryCreatesFor(budgetId)

internal fun BudgetEditQueue.resolveCategoryGroupId(
    budgetId: String,
    groupId: String,
): String = budgetReorderQueue.resolveCategoryGroupId(budgetId, groupId)
