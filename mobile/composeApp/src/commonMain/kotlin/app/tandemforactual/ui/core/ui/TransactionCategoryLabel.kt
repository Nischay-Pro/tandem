package app.tandemforactual.ui.core.ui

/** [transferLabel] for a transfer between budget accounts, which has no category in Actual, otherwise [category]. */
internal fun transactionCategoryLabel(
    category: String,
    categoryId: String?,
    isTransfer: Boolean,
    transferLabel: String,
): String = if (isTransfer && categoryId.isNullOrEmpty()) transferLabel else category
