@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.BudgetEquation
import app.tandemforactual.ui.feature.budget.BudgetMonthsView
import app.tandemforactual.ui.feature.budget.EquationTerm
import app.tandemforactual.ui.feature.budget.budgetEquation
import app.tandemforactual.ui.feature.budget.grid.GridValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_equation_add_term
import app.tandemforactual.ui.generated.resources.budget_equation_first_term
import app.tandemforactual.ui.generated.resources.budget_equation_result_term
import app.tandemforactual.ui.generated.resources.budget_equation_subtract_term
import app.tandemforactual.ui.generated.resources.budget_months_side_by_side
import app.tandemforactual.ui.generated.resources.budget_months_side_by_side_detail
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Switches the budget between one month and several side by side. */
@Composable
internal fun BudgetMonthsToggle(
    months: BudgetMonthsView,
    state: AppState,
) {
    SurfaceCard {
        ToggleRow(
            stringResource(Res.string.budget_months_side_by_side),
            pluralStringResource(Res.plurals.budget_months_side_by_side_detail, months.monthIds.size, months.monthIds.size),
            checked = months.enabled,
            onChange = months.onEnabledChange,
        )
        if (months.sideBySide) {
            SegmentedSelector(GridValue.entries.map { stringResource(it.label) to (it == months.grid.value) }) {
                months.grid.value = GridValue.entries[it]
            }
            months.summary(state.selectedMonthId)?.let { budgetEquation(it, state.isTrackingBudget) }?.let { BudgetEquationText(state, it) }
        }
    }
}

/** The selected month's figures written out as the sum that gives its result. */
@Composable
private fun BudgetEquationText(
    state: AppState,
    equation: BudgetEquation,
) {
    fun amount(term: EquationTerm) = state.maskedCurrency(term.minor)
    val sum =
        equation.terms.mapIndexed { index, term ->
            val template =
                when {
                    term.subtract -> Res.string.budget_equation_subtract_term
                    index > 0 -> Res.string.budget_equation_add_term
                    else -> Res.string.budget_equation_first_term
                }
            stringResource(template, stringResource(term.label), amount(term))
        }
    val result = stringResource(Res.string.budget_equation_result_term, stringResource(equation.result.label), amount(equation.result))
    Text(
        (sum + result).joinToString("  "),
        Modifier.padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemSpacing.small),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        style = tabularTextStyle,
    )
}
