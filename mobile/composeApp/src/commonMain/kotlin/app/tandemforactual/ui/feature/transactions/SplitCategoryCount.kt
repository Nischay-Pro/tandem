package app.tandemforactual.ui.feature.transactions

import app.tandemforactual.ui.core.state.SplitLine

/** A part that moves money to another account without naming a category isn't a category. */
internal fun List<SplitLine>.splitCategoryCount(): Int = count { !it.budgetTransfer || it.categoryName.isNotBlank() }
