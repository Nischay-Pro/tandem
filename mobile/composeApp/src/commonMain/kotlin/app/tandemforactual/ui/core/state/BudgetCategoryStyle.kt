package app.tandemforactual.ui.core.state

/** How the budget screen draws each category and its progress. */
internal enum class BudgetCategoryStyle {
    /** Rows with a slim progress bar under the amounts, unless the layout is compact. */
    ROWS,

    /** Cards with a full progress bar and what's remaining or over. */
    CARDS,

    /** Rows with a small progress ring beside the available amount. */
    RINGS,
}

internal fun budgetCategoryStyleNamed(
    name: Any?,
    fallback: BudgetCategoryStyle,
): BudgetCategoryStyle = BudgetCategoryStyle.entries.firstOrNull { it.name == name } ?: fallback
