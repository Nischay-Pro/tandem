package app.tandemforactual.ui.feature.budget

import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_equation_available
import app.tandemforactual.ui.generated.resources.budget_equation_budgeted
import app.tandemforactual.ui.generated.resources.budget_equation_held
import app.tandemforactual.ui.generated.resources.budget_equation_income
import app.tandemforactual.ui.generated.resources.budget_equation_overspent_last_month
import app.tandemforactual.ui.generated.resources.budget_equation_refunds
import app.tandemforactual.ui.generated.resources.budget_equation_saved
import app.tandemforactual.ui.generated.resources.budget_equation_spent
import app.tandemforactual.ui.generated.resources.budget_to_budget
import kotlin.math.abs
import org.jetbrains.compose.resources.StringResource

/** One figure in a month's equation; [subtract] puts a minus before it. */
internal data class EquationTerm(
    val label: StringResource,
    val minor: Long,
    val subtract: Boolean = false,
)

/** Takes [amount] off, or adds it back when it's negative, so a minus never sits before a negative amount; as Actual's totals do. */
private fun subtracted(
    label: StringResource,
    amount: Long,
) = EquationTerm(label, abs(amount), subtract = amount >= 0L)

/** A month's figures written as the sum that produces its result. */
internal data class BudgetEquation(
    val terms: List<EquationTerm>,
    val result: EquationTerm,
)

/**
 * Envelope: available − overspent last month − budgeted − held = to budget. Tracking: income − spent = saved.
 */
internal fun budgetEquation(
    month: LiveBudgetMonthSummary,
    tracking: Boolean,
): BudgetEquation? {
    if (tracking) {
        val income = month.totalIncomeMinor ?: return null
        val activity = month.totalSpentMinor ?: return null
        val refunds = activity > 0L
        return BudgetEquation(
            listOf(
                EquationTerm(Res.string.budget_equation_income, income),
                EquationTerm(
                    if (refunds) Res.string.budget_equation_refunds else Res.string.budget_equation_spent,
                    abs(activity),
                    subtract = !refunds,
                ),
            ),
            EquationTerm(Res.string.budget_equation_saved, income + activity),
        )
    }
    val available = month.incomeAvailableMinor ?: return null
    val toBudget = month.toBudgetMinor ?: return null
    val overspent = abs(month.lastMonthOverspentMinor ?: 0L)
    val heldFromMonth = month.heldForNextMonthMinor ?: 0L
    val budgeted = month.totalBudgetedMinor?.let { -it } ?: (available - overspent - heldFromMonth - toBudget)
    val held = available - overspent - budgeted - toBudget
    val terms =
        listOfNotNull(
            EquationTerm(Res.string.budget_equation_available, available),
            EquationTerm(Res.string.budget_equation_overspent_last_month, overspent, subtract = true).takeIf { overspent != 0L },
            subtracted(Res.string.budget_equation_budgeted, budgeted),
            subtracted(Res.string.budget_equation_held, held).takeIf { held != 0L },
        )
    return BudgetEquation(terms, EquationTerm(Res.string.budget_to_budget, toBudget))
}
