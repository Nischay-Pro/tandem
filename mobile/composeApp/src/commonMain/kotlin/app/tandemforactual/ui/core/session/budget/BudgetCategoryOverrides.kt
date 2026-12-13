package app.tandemforactual.ui.core.session.budget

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

internal fun BudgetEditQueue.pendingCategoryGroupCreatesFor(budgetId: String): List<LiveCategoryGroupSummary> =
    budgetReorderQueue.pendingCategoryGroupCreatesFor(budgetId)

internal fun BudgetEditQueue.pendingCategoryCreatesFor(budgetId: String) = budgetReorderQueue.pendingCategoryCreatesFor(budgetId)

internal fun BudgetEditQueue.resolveCategoryGroupId(
    budgetId: String,
    groupId: String,
): String = budgetReorderQueue.resolveCategoryGroupId(budgetId, groupId)
