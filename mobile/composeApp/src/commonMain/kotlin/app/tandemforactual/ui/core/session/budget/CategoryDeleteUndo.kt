package app.tandemforactual.ui.core.session.budget

/**
 * Takes back the category delete queued as [deleteOperationId]: still waiting on this device, it's dropped; rejected, or
 * stopped by a newer change, it's discarded; already sent, a restore follows that keeps the category hidden until it
 * brings it back exactly.
 */
internal suspend fun BudgetEditQueue.undoBudgetCategoryDelete(
    budgetId: String,
    categoryId: String,
    deleteOperationId: String,
    encryptionPassword: String?,
): Boolean =
    undoEdit(budgetId, deleteOperationId) {
        enqueueBudgetCategoryRestore(budgetId, categoryId, encryptionPassword)
    }
