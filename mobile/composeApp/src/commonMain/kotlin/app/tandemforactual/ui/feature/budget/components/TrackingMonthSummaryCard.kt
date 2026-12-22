@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.TrackingMonthFigures
import app.tandemforactual.ui.core.state.categoryCountLabel
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.isBudgetSectionCollapsed
import app.tandemforactual.ui.core.state.toggleBudgetSection
import app.tandemforactual.ui.core.state.trackingMonthFigures
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.CollapsibleSectionCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemRevealEnter
import app.tandemforactual.ui.design.theme.tandemRevealExit
import app.tandemforactual.ui.feature.budget.BillsStillDue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_equation_income
import app.tandemforactual.ui.generated.resources.budget_equation_saved
import app.tandemforactual.ui.generated.resources.budget_month_summary
import app.tandemforactual.ui.generated.resources.budget_over_budget
import app.tandemforactual.ui.generated.resources.budget_overspent
import app.tandemforactual.ui.generated.resources.budget_plan_ahead
import app.tandemforactual.ui.generated.resources.budget_plan_behind
import app.tandemforactual.ui.generated.resources.budget_plan_on_plan
import app.tandemforactual.ui.generated.resources.budget_projected_savings
import app.tandemforactual.ui.generated.resources.budget_received_of_expected
import app.tandemforactual.ui.generated.resources.budget_spent_of_budgeted
import app.tandemforactual.ui.generated.resources.budget_tracking_spending
import app.tandemforactual.ui.generated.resources.session_dot_pair
import com.composables.icons.lucide.Banknote
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Target
import com.composables.icons.lucide.TriangleAlert
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A tracking budget's month: income against what was expected, spending against the plan, and what was saved. */
@Composable
internal fun TrackingMonthSummaryCard(
    state: AppState,
    summaryKey: String,
    groups: List<LiveCategoryGroupSummary>,
    billsDue: BillsStillDue,
    month: LiveBudgetMonthSummary?,
    sectionSpacing: Dp,
) {
    val figures = remember(groups, month) { trackingMonthFigures(groups, month) }
    val savedColor = if (figures.savedMinor < 0) tandemPalette.negative else tandemPalette.positive
    val projected = savingsProjected(state.selectedMonthId, rememberTodayIsoDate())
    val headlineColor = if (projected) tandemPalette.warning else savedColor
    val expanded = !state.isBudgetSectionCollapsed(summaryKey)
    Column {
        CollapsibleSectionCard(
            stringResource(Res.string.budget_month_summary, state.selectedMonth),
            stringResource(
                Res.string.session_dot_pair,
                categoryCountLabel(groups.sumOf { it.categories.size }).resolve(),
                stringResource(if (projected) Res.string.budget_projected_savings else savedLabel(figures)),
            ),
            actionContent = {
                val headlineMinor = if (projected) figures.plannedSavingsMinor else figures.savedMinor
                SummaryAmount(state, headlineMinor, headlineColor, TandemTypography.label)
            },
            actionColor = headlineColor,
            expanded = expanded,
            onToggleExpanded = { state.toggleBudgetSection(summaryKey) },
        ) {}
        AnimatedVisibility(
            visible = expanded,
            enter = tandemRevealEnter(tandemReduceMotion),
            exit = tandemRevealExit(tandemReduceMotion),
        ) {
            SurfaceCard(Modifier.padding(top = sectionSpacing)) {
                Column {
                    TrackingMeterRow(
                        state,
                        TrackingMeter(
                            Res.string.budget_equation_income,
                            Lucide.Banknote,
                            figures.receivedIncomeMinor,
                            figures.expectedIncomeMinor,
                        ),
                        Res.string.budget_received_of_expected,
                        tandemPalette.positive,
                    )
                    DividerLine()
                    val over = figures.spentMinor > figures.budgetedMinor
                    TrackingMeterRow(
                        state,
                        TrackingMeter(Res.string.budget_tracking_spending, Lucide.Receipt, figures.spentMinor, figures.budgetedMinor),
                        Res.string.budget_spent_of_budgeted,
                        if (over) tandemPalette.negative else tandemPalette.accent,
                    )
                    DividerLine()
                    if (projected) ProjectedSavingsRow(state, figures.plannedSavingsMinor)
                    TrackingSavedRow(state, figures, savedColor)
                    TrackingOverspentRow(state, figures)
                    BudgetStillToSpendRow(state, isLiveBudget = true, billsDue = billsDue, totalBalanceMinor = month?.totalBalanceMinor)
                }
            }
        }
    }
}

/** Actual heads the current month and later ones with what the plan would save, and earlier ones with what was saved. */
internal fun savingsProjected(
    monthId: String,
    todayIso: String,
): Boolean = monthId >= monthIdOf(todayIso)

/** "Saved" or "Overspent" for the month, which is what Actual's tracking budget shows at the top of a past month. */
internal fun savedLabel(figures: TrackingMonthFigures): StringResource =
    if (figures.savedMinor < 0) Res.string.budget_overspent else Res.string.budget_equation_saved

/** How this month's savings compare with what the plan leaves over. */
internal fun savedAgainstPlanLabel(
    figures: TrackingMonthFigures,
    format: (Long) -> String,
): UiText {
    val difference = figures.savedAgainstPlanMinor
    val plan = format(figures.plannedSavingsMinor)
    return when {
        difference > 0 -> uiText(Res.string.budget_plan_ahead, plan, format(difference))
        difference < 0 -> uiText(Res.string.budget_plan_behind, plan, format(-difference))
        else -> uiText(Res.string.budget_plan_on_plan, plan)
    }
}

private class TrackingMeter(
    val title: StringResource,
    val icon: ImageVector,
    val actualMinor: Long,
    val plannedMinor: Long,
)

@Composable
private fun TrackingMeterRow(
    state: AppState,
    meter: TrackingMeter,
    sentence: StringResource,
    color: Color,
) {
    val fraction =
        when {
            meter.plannedMinor > 0 -> (meter.actualMinor.toDouble() / meter.plannedMinor).toFloat()
            meter.actualMinor > 0 -> 1f
            else -> 0f
        }
    Column(Modifier.padding(bottom = TandemSpacing.medium)) {
        ListRow(
            stringResource(meter.title),
            if (state.privacyModeEnabled) {
                null
            } else {
                stringResource(sentence, state.formatCurrency(meter.actualMinor), state.formatCurrency(meter.plannedMinor))
            },
            leading = RowLeading.Icon(meter.icon),
            trailingContent = { SummaryAmount(state, meter.actualMinor, tandemPalette.text, TandemTypography.compactBody) },
        )
        ProgressBar(
            fraction,
            color,
            Modifier.padding(horizontal = TandemLayout.listRowHorizontalInset),
        )
    }
}

@Composable
private fun ProjectedSavingsRow(
    state: AppState,
    plannedSavingsMinor: Long,
) {
    ListRow(
        stringResource(Res.string.budget_projected_savings),
        leading = RowLeading.Icon(Lucide.Target),
        trailingContent = { SummaryAmount(state, plannedSavingsMinor, tandemPalette.warning, TandemTypography.compactBody) },
    )
    DividerLine()
}

@Composable
private fun TrackingSavedRow(
    state: AppState,
    figures: TrackingMonthFigures,
    color: Color,
) {
    ListRow(
        stringResource(savedLabel(figures)),
        if (state.privacyModeEnabled) null else savedAgainstPlanLabel(figures) { state.formatCurrency(it) }.resolve(),
        leading = RowLeading.Icon(Lucide.PiggyBank),
        trailingContent = { SummaryAmount(state, figures.savedMinor, color, TandemTypography.compactBody) },
    )
}

@Composable
private fun TrackingOverspentRow(
    state: AppState,
    figures: TrackingMonthFigures,
) {
    if (figures.overspentCategories == 0) return
    DividerLine()
    ListRow(
        stringResource(Res.string.budget_over_budget),
        categoryCountLabel(figures.overspentCategories).resolve(),
        leading = RowLeading.Icon(Lucide.TriangleAlert),
        trailingContent = { SummaryAmount(state, figures.overspentMinor, tandemPalette.negative, TandemTypography.compactBody) },
    )
}

@Composable
private fun SummaryAmount(
    state: AppState,
    amountMinor: Long,
    color: Color,
    fontSize: TextUnit,
) {
    PrivacyAmountText(
        state.formatCurrency(amountMinor),
        privacyModeEnabled = state.privacyModeEnabled,
        fractionDigits = state.currencyFractionDigitsForDisplay,
        animateChanges = true,
        color = color,
        fontSize = fontSize,
        fontWeight = FontWeight.SemiBold,
    )
}
