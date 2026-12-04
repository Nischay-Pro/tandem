package app.tandemforactual.ui.feature.budget.grid

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_equation_budgeted
import app.tandemforactual.ui.generated.resources.budget_equation_spent
import app.tandemforactual.ui.generated.resources.budget_grid_all
import app.tandemforactual.ui.generated.resources.budget_grid_balance
import org.jetbrains.compose.resources.StringResource

/** Which of a month's figures the budget grid shows in each cell. */
internal enum class GridValue(
    val label: StringResource,
) {
    ALL(Res.string.budget_grid_all),
    BUDGETED(Res.string.budget_equation_budgeted),
    SPENT(Res.string.budget_equation_spent),
    BALANCE(Res.string.budget_grid_balance),
    ;

    /** The figures shown: all three in order, or just the one chosen. */
    val columns: List<GridValue> get() = if (this == ALL) listOf(BUDGETED, SPENT, BALANCE) else listOf(this)
}
