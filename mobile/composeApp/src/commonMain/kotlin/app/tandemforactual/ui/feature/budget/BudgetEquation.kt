package app.tandemforactual.ui.feature.budget

import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import kotlin.math.abs

/** One figure in a month's equation; [subtract] puts a minus before it. */
internal data class EquationTerm(
    val label: String,
    val minor: Long,
    val subtract: Boolean = false,
)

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
                EquationTerm("Income", income),
                EquationTerm(if (refunds) "Refunds" else "Spent", abs(activity), subtract = !refunds),
            ),
            EquationTerm("Saved", income - activity),
        )
    }
    val available = month.incomeAvailableMinor ?: return null
    val toBudget = month.toBudgetMinor ?: return null
    val overspent = abs(month.lastMonthOverspentMinor ?: 0L)
    val heldFromMonth = month.heldForNextMonthMinor ?: 0L
    val budgeted = month.totalBudgetedMinor?.let(::abs) ?: (available - overspent - heldFromMonth - toBudget)
    val held = available - overspent - budgeted - toBudget
    val terms =
        listOfNotNull(
            EquationTerm("Available", available),
            EquationTerm("Overspent last month", overspent, subtract = true).takeIf { overspent != 0L },
            EquationTerm("Budgeted", budgeted, subtract = true),
            EquationTerm("Held", held, subtract = true).takeIf { held != 0L },
        )
    return BudgetEquation(terms, EquationTerm("To budget", toBudget))
}
