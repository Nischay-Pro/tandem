package app.tandemforactual.ui.feature.sync

internal data class BudgetAmountChange(
    val label: String,
    val before: String,
    val after: String,
    val hidden: Boolean = false,
)
