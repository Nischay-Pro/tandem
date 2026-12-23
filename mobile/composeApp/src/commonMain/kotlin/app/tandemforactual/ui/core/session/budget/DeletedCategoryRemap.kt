package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.store.remapPendingCategoryReferences
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.state.categoryGroupIds

/** The categories [request] deletes into a transfer category, by id; a group delete takes those it holds. */
internal fun BudgetEditQueue.deletedCategoriesOf(request: QueuedBudgetReorder): Set<String> =
    when {
        request.targetId == null -> {
            emptySet()
        }

        request.kind == BudgetReorderKind.DELETE_CATEGORY -> {
            setOf(request.itemId)
        }

        request.kind == BudgetReorderKind.DELETE_CATEGORY_GROUP -> {
            categoryGroupIds(host.categoryRecords, categoryGroupIdOverridesFor(request.budgetId))
                .filterValues { it == request.itemId }
                .keys
        }

        else -> {
            emptySet()
        }
    }

/** Moves the unsent transactions, split parts included, that name a category [request] deleted into its transfer category. */
internal suspend fun BudgetEditQueue.remapDeletedCategories(
    request: QueuedBudgetReorder,
    deleted: Set<String>,
) {
    val target = request.targetId ?: return
    deleted.forEach { host.repository?.remapPendingCategoryReferences(request.budgetId, it, target) }
}
