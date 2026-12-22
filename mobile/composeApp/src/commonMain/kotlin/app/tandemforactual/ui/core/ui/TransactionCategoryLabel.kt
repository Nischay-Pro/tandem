package app.tandemforactual.ui.core.ui

/** [transferLabel] for a transfer that has no category in Actual ([betweenBudgetAccounts]), otherwise [category]. */
internal fun transactionCategoryLabel(
    category: String,
    categoryId: String?,
    betweenBudgetAccounts: Boolean,
    transferLabel: String,
): String = if (betweenBudgetAccounts && categoryId.isNullOrEmpty()) transferLabel else category
